// Earlier versions of circuits (desktop: `FileMetaGraphHistoryService`), kept in their own IndexedDB database in the
// engine worker. Unlike the project files, they aren't loaded at startup: only the open history dialog reads them.
// The stored content is the circuit file (`<root>/<library>/<circuit>.cir`) as it was.

const DB_NAME = 'antares-history'
const VERSIONS = 'versions'
const CONTENTS = 'contents'

/** Saving keeps the version before it at most this often per circuit. */
const AUTO_INTERVAL = 5 * 60_000
/**
 * Saving keeps the version before it anyway when it removes this many parts and wires, and at least this share of
 * them, e.g. when everything is deleted: work that undo can't bring back once the circuit is left.
 */
const LARGE_REMOVAL = 3
const LARGE_REMOVAL_SHARE = 0.2

/** Reasons of versions kept by the history itself (the page shows them translated). */
export const AUTOSAVE = 'Autosave'
export const BEFORE_REMOVAL = 'Before removing parts'
export const ON_LEAVING = 'On leaving'
/** At most this many versions per circuit, and this much content in all; the oldest go first. */
const MAX_PER_CIRCUIT = 30
const MAX_TOTAL_SIZE = 30 * 1024 * 1024

export interface Version {
	id: number
	/** The path of the circuit file */
	path: string
	time: number
	/** Why it was kept, e.g. "Before extracting a sub-circuit" */
	reason: string
	/** The circuit's name, if known (versions kept before deleting a circuit have it) */
	name?: string
	/** The content's size in bytes (UTF-8) */
	size: number
}

/**
 * The number of components (parts, wires, texts, figures, images) of circuit file [content]: the elements with an
 * `id` in the circuit's drawing, before its symbol (`<container>`).
 */
export function componentCount(content: string): number {
	const start = /<components(\/?)>/.exec(content)
	// None, or `<components/>`
	if (!start || start[1]) return 0
	const end = content.indexOf('<container>', start.index)
	return content.slice(start.index, end < 0 ? undefined : end).match(/<\w+ _id='\d+' id='\d+'/g)?.length ?? 0
}

/** The size of [text] in bytes as UTF-8, how it is mostly stored. */
export function byteSize(text: string): number {
	let size = text.length
	for (let i = 0; i < text.length; i++) {
		const c = text.charCodeAt(i)
		if (c < 0x80) continue
		if (c < 0x800) size += 1
		// A surrogate pair takes 4 bytes for its 2 units, everything else up to U+FFFF 3 bytes
		else if (c >= 0xd800 && c <= 0xdbff && (text.charCodeAt(i + 1) & 0xfc00) === 0xdc00) {
			size += 2
			i++
		} else size += 2
	}
	return size
}

const isCircuit = (path: string) => /^(projects|user)\/[^/]+\/[^/]+\.cir$/.test(path)

function request<T>(r: IDBRequest): Promise<T> {
	return new Promise((resolve, reject) => {
		r.onsuccess = () => resolve(r.result as T)
		r.onerror = () => reject(r.error)
	})
}

function done(tx: IDBTransaction): Promise<void> {
	return new Promise((resolve, reject) => {
		tx.oncomplete = () => resolve()
		tx.onabort = tx.onerror = () => reject(tx.error ?? new Error('History transaction failed'))
	})
}

export class History {
	private db: Promise<IDBDatabase> | null = null
	/** When saving last kept a version, by path. */
	private readonly lastAuto = new Map<string, number>()
	/** Circuits changed since their last version was kept. */
	private readonly changed = new Set<string>()
	/** Operations run one after another, so that pruning sees every added version. */
	private queue: Promise<unknown> = Promise.resolve()

	private open(): Promise<IDBDatabase> {
		return (this.db ??= new Promise((resolve, reject) => {
			const r = indexedDB.open(DB_NAME, 1)
			r.onupgradeneeded = () => {
				r.result.createObjectStore(VERSIONS, { keyPath: 'id', autoIncrement: true }).createIndex('path', 'path')
				r.result.createObjectStore(CONTENTS)
			}
			r.onsuccess = () => resolve(r.result)
			r.onerror = () => reject(r.error)
		}))
	}

	private enqueue<T>(op: () => Promise<T>): Promise<T> {
		const result = this.queue.then(op)
		this.queue = result.catch((e: unknown) => console.warn('Circuit history:', e))
		return result
	}

	/**
	 * Called before circuit file [path] is overwritten with [next]: keeps the [previous] content now and then, and
	 * before most of it is removed, unless it is empty.
	 */
	beforeWrite(path: string, previous: string | null, next: string) {
		if (previous === null || previous === next || !isCircuit(path)) return
		this.changed.add(path)
		const before = componentCount(previous)
		if (before === 0) return
		const removed = before - componentCount(next)
		const now = Date.now()
		if (removed >= LARGE_REMOVAL && removed >= before * LARGE_REMOVAL_SHARE) {
			this.lastAuto.set(path, now)
			void this.add(path, previous, BEFORE_REMOVAL).catch(() => {})
		} else if (now - (this.lastAuto.get(path) ?? 0) >= AUTO_INTERVAL) {
			this.lastAuto.set(path, now)
			void this.add(path, previous, AUTOSAVE).catch(() => {})
		}
	}

	/**
	 * Called when circuit file [path] is closed with [content]: keeps it if it changed since its last version, as its
	 * undo history is gone then.
	 */
	left(path: string, content: string | null) {
		if (content === null || !this.changed.delete(path) || componentCount(content) === 0) return
		this.lastAuto.set(path, Date.now())
		void this.add(path, content, ON_LEAVING).catch(() => {})
	}

	/** Keeps [content] of circuit file [path] as a version; returns its id (the latest one's if unchanged). */
	add(path: string, content: string, reason: string, name?: string): Promise<number | null> {
		if (!isCircuit(path)) return Promise.resolve(null)
		return this.enqueue(async () => {
			const db = await this.open()
			const latest = (await this.versions(db, path))[0]
			const size = byteSize(content)
			if (latest && latest.size === size && !name) {
				const same = await request<string | undefined>(db.transaction(CONTENTS).objectStore(CONTENTS).get(latest.id))
				if (same === content) return latest.id
			}
			const tx = db.transaction([VERSIONS, CONTENTS], 'readwrite')
			const version: Omit<Version, 'id'> = { path, time: Date.now(), reason, name, size }
			const id = await request<number>(tx.objectStore(VERSIONS).add(version))
			tx.objectStore(CONTENTS).put(content, id)
			await done(tx)
			await this.prune(db)
			return id
		})
	}

	/** The versions of circuit file [path], newest first. */
	async list(path: string): Promise<Version[]> {
		return this.enqueue(async () => this.versions(await this.open(), path))
	}

	/** The versions of all circuit files below [prefix] (e.g. a project's folder), newest first. */
	async listAll(prefix: string): Promise<Version[]> {
		return this.enqueue(async () => {
			const all = await request<Version[]>((await this.open()).transaction(VERSIONS).objectStore(VERSIONS).getAll())
			return all.filter((v) => v.path.startsWith(prefix)).sort((a, b) => b.time - a.time)
		})
	}

	async content(id: number): Promise<string | null> {
		return this.enqueue(async () => (await request<string | undefined>((await this.open()).transaction(CONTENTS).objectStore(CONTENTS).get(id))) ?? null)
	}

	/** The folders (e.g. "projects/<uuid>/") that have versions. */
	folders(): Promise<string[]> {
		return this.enqueue(async () => {
			const db = await this.open()
			const folders = new Set<string>()
			// One step per circuit, not per version
			await new Promise<void>((resolve, reject) => {
				const cursor = db.transaction(VERSIONS).objectStore(VERSIONS).index('path').openKeyCursor(null, 'nextunique')
				cursor.onsuccess = () => {
					const c = cursor.result
					if (!c) return resolve()
					const path = String(c.key)
					folders.add(path.slice(0, path.lastIndexOf('/') + 1))
					c.continue()
				}
				cursor.onerror = () => reject(cursor.error)
			})
			return [...folders]
		})
	}

	/**
	 * Forgets the versions of all circuit files below [prefix], e.g. of a deleted project, if [stillWanted] (checked
	 * right before, as other operations may run first).
	 */
	removeAll(prefix: string, stillWanted: () => boolean = () => true): Promise<void> {
		return this.enqueue(async () => {
			const db = await this.open()
			const all = await request<Version[]>(db.transaction(VERSIONS).objectStore(VERSIONS).getAll())
			if (stillWanted()) await this.remove(db, all.filter((v) => v.path.startsWith(prefix)).map((v) => v.id))
		})
	}

	private async versions(db: IDBDatabase, path: string): Promise<Version[]> {
		const list = await request<Version[]>(db.transaction(VERSIONS).objectStore(VERSIONS).index('path').getAll(path))
		return list.sort((a, b) => b.time - a.time || b.id - a.id)
	}

	/** Removes the oldest versions beyond the limits. */
	private async prune(db: IDBDatabase) {
		const all = (await request<Version[]>(db.transaction(VERSIONS).objectStore(VERSIONS).getAll())).sort((a, b) => b.id - a.id)
		const perPath = new Map<string, number>()
		let total = 0
		const obsolete: number[] = []
		for (const v of all) {
			const count = (perPath.get(v.path) ?? 0) + 1
			perPath.set(v.path, count)
			total += v.size
			if (count > MAX_PER_CIRCUIT || total > MAX_TOTAL_SIZE) obsolete.push(v.id)
		}
		await this.remove(db, obsolete)
	}

	private async remove(db: IDBDatabase, ids: number[]) {
		if (ids.length === 0) return
		const tx = db.transaction([VERSIONS, CONTENTS], 'readwrite')
		for (const id of ids) {
			tx.objectStore(VERSIONS).delete(id)
			tx.objectStore(CONTENTS).delete(id)
		}
		await done(tx)
	}
}
