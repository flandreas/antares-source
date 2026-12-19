// The page's handle on the engine worker, which runs the Kotlin editor, simulation and drawing (see engineHost.ts).
// Reads come from snapshots the worker pushes after every change (watched queries); writes are asynchronous calls.
import type * as lib from 'jabbah-antares'
import type { CanvasPort } from './canvasHost'
import type { SaveStatus } from './fileStore'
import type { CanvasBinding, CanvasMetrics, EngineChoice, EngineKind, FromWorker, InputEvent, SampleEntry, ToWorker } from './protocol'
import { engineSettings } from './settings'
import { TabLock } from './tabLock'
import { language, locale } from '../i18n'
import { t } from '../i18n/en/core'
import type { ActionName, EditorState, Message, PaletteNode, ProjectEntry, ProjectNode, PropertySheet, StepTarget } from './types'

type KotlinEditor = InstanceType<typeof lib.io.antarescircuit.antares.web.AntaresWebEditor>

/** An asynchronous view of a Kotlin API object: its methods return promises. */
export type Remote<T> = {
	[K in keyof T]: T[K] extends (...args: infer A) => infer R
		? (...args: A) => Promise<Awaited<R>>
		: T[K] extends object
			? Remote<T[K]>
			: never
}

const DATA_URL = new URL(`${import.meta.env.BASE_URL}data`, location.href).href
const WASM_DIR = new URL(`${import.meta.env.BASE_URL}${__WASM_DIR__}`, location.href).href

function selectedEngine(): EngineChoice {
	const param = new URLSearchParams(location.search).get('engine')
	return param === 'js' || param === 'wasm' ? param : 'auto'
}

/** How wires are drawn: drag from pin to pin, or click pins and waypoints. */
export type ConnectMethod = 'autoLayout' | 'setPoints'

export interface LibraryEntry {
	uuid: string
	name: string
	description: string
	/** Imported directly by the open project */
	imported: boolean
	/** Available through another imported library */
	indirect: boolean
}

export interface SampleInfo {
	uuid: string
	name: string
	description: string
}

/** Prefix of HTML drag data types carrying palette keys (see Kotlin `WebLibrary.bindDropTarget`). */
export const DRAG_TYPE_PREFIX = 'application/x-antares-'

/** Drag data types are lower-cased by browsers, so keys are hex-encoded. */
export function dragType(key: string): string {
	return DRAG_TYPE_PREFIX + [...key].map((c) => c.charCodeAt(0).toString(16).padStart(2, '0')).join('')
}

type Listener = () => void

/** An error whose message is looked up when read. */
function lazyError(message: () => string): Error {
	const error = new Error()
	Object.defineProperty(error, 'message', { get: message })
	return error
}

/** An empty list that keeps its identity, for React. */
const NONE: never[] = []

/** The queries every page needs, watched from the start. */
const BASE_QUERIES: Record<string, string[]> = {
	state: ['state'],
	items: ['items'],
	properties: ['properties'],
	palette: ['palette'],
	projects: ['projects'],
}

function queryKey(path: string[], args: unknown[]): string {
	return args.length ? `${path.join('.')}(${JSON.stringify(args)})` : path.join('.')
}

export class Engine implements CanvasPort {
	readonly tabLock = new TabLock()
	private worker!: Worker
	private listeners = new Set<Listener>()
	private messageListeners = new Set<(m: Message) => void>()
	private messageId = 0
	private requestId = 0
	private readonly calls = new Map<number, { resolve: (v: unknown) => void; reject: (e: Error) => void }>()
	/** Finished calls waiting for the update that carries their effects. */
	private readonly settling: Array<{ after: number; settle: () => void }> = []
	private lastUpdate = 0
	/** Calls sent and not yet settled; their changes may not have reached the worker's storage. */
	private inFlight = 0
	private fatalError: string | null = null
	private readonly fatalListeners = new Set<(message: string) => void>()

	/** Raw JSON of watched queries and their parsed values, parsed on first read. */
	private readonly raw = new Map<string, string>()
	private readonly parsed = new Map<string, unknown>()
	private readonly watchCounts = new Map<string, number>()
	private saveStatus: SaveStatus = 'saved'
	private saveError: string | null = null

	private canvasId = 0
	private readonly cursorListeners = new Map<number, (cursor: string) => void>()
	private readonly focusListeners = new Map<number, () => void>()

	/** Answers yes/no questions from the editor; the UI replaces this with its own dialog. */
	confirmHandler: (question: string) => Promise<boolean> = (q) => Promise.resolve(window.confirm(q))

	/** Increments with every change, so React can subscribe via useSyncExternalStore. */
	version = 0

	/** The zoom factor of the circuit view (device pixels per model unit). */
	zoom = 1

	/** Which engine backend is active in the worker ('wasm' or 'js'), once started. */
	engineKind: EngineKind | null = null

	private starting: Promise<void> | null = null

	/** Whether the engine started (a later failure is a crash, not a start problem). */
	started = false

	/** Starts the engine worker once; repeated calls return the same promise. */
	start(dark: boolean): Promise<void> {
		return (this.starting ??= this.startImpl(dark))
	}

	private async startImpl(dark: boolean): Promise<void> {
		if (typeof OffscreenCanvas === 'undefined' || !('transferControlToOffscreen' in HTMLCanvasElement.prototype)) {
			// Checked while the page may still load its language, so the message is looked up when shown
			throw lazyError(() => t('browserTooOld'))
		}
		// Another tab takes over: save, then leave the stored files to it. While starting there is nothing to save,
		// so starting stops (the page shows that the editor moved to the other tab).
		let movedAway = false
		const stopStarting = () => {
			movedAway = true
			this.startFailed?.(new Error(t('movedToOtherTab')))
		}
		this.tabLock.onTakeover = async () => {
			if (!this.started) return stopStarting()
			await this.flush()
			this.send({ t: 'suspendFiles' })
		}
		// Taken without a handover: the other tab is already editing, so stop writing without saving first
		this.tabLock.onRevoked = () => {
			if (!this.started) stopStarting()
			else this.send({ t: 'suspendFiles' })
		}
		const choice = selectedEngine()
		try {
			await this.launch(dark, choice)
		} catch (e) {
			// Anything going wrong on Wasm before the editor is up gets a second chance with a clean JS engine
			if (movedAway || choice !== 'auto' || this.engineKind === 'js') throw e
			console.warn('The Kotlin/Wasm engine failed to start, using Kotlin/JS:', e)
			this.raw.clear()
			this.parsed.clear()
			this.lastUpdate = 0
			this.engineKind = null
			await this.launch(dark, 'js')
		}
		this.started = true
		this.worker.onerror = (e) => this.fail(e.message || t('engineStopped'))
		this.worker.onmessageerror = () => this.fail(t('engineUnreadable'))
	}

	/**
	 * Starts a worker with the [choice] of engine and waits for the editor's first state. A failed launch ends its
	 * worker, so a retry starts clean.
	 */
	private async launch(dark: boolean, choice: EngineChoice): Promise<void> {
		const worker = new Worker(new URL('./engine.worker.ts', import.meta.url), { type: 'module', name: 'antares-engine' })
		this.worker = worker
		try {
			const failed = new Promise<never>((_, reject) => {
				this.startFailed = reject
				worker.onerror = (e) => reject(new Error(e.message || t('engineCouldNotStart')))
				worker.onmessageerror = () => reject(new Error(t('engineUnreadableStart')))
			})
			const started = new Promise<void>((resolve, reject) => {
				this.onStarted = (error) => (error ? reject(new Error(error)) : resolve())
			})
			worker.onmessage = (e: MessageEvent<FromWorker>) => this.receive(e.data)
			this.send({ t: 'start', dark, settings: engineSettings, dataUrl: DATA_URL, wasmDir: WASM_DIR, engine: choice })
			await Promise.race([started, failed])
			const firstState = new Promise<void>((resolve) => (this.onFirstState = resolve))
			for (const [key, path] of Object.entries(BASE_QUERIES)) this.send({ t: 'watch', key, path, args: [] })
			await Promise.race([firstState, failed])
		} catch (e) {
			worker.terminate()
			throw e
		} finally {
			this.startFailed = null
			this.onStarted = null
			this.onFirstState = null
		}
	}

	/** Rejects the running [launch]; crashes before the editor is up are start failures. */
	private startFailed: ((error: Error) => void) | null = null

	private onStarted: ((error?: string) => void) | null = null
	private onFirstState: (() => void) | null = null

	private send(message: ToWorker, transfer: Transferable[] = []) {
		this.worker.postMessage(message, transfer)
	}

	private receive(m: FromWorker) {
		switch (m.t) {
			case 'started':
				if (m.engine) {
					this.engineKind = m.engine
					document.documentElement.dataset.engine = m.engine
				}
				if (m.samples) this.samples = m.samples
				this.onStarted?.(m.error)
				break
			case 'result': {
				const call = this.calls.get(m.id)
				this.calls.delete(m.id)
				const settle = () => {
					if (m.error !== undefined) call?.reject(new Error(m.error))
					else call?.resolve(m.value)
				}
				if (m.after === undefined || m.after <= this.lastUpdate) settle()
				else this.settling.push({ after: m.after, settle })
				break
			}
			case 'update': {
				this.lastUpdate = m.seq
				// Updates that change nothing (e.g. after a call without effect) don't re-render the page
				let changed = m.saveStatus !== this.saveStatus || m.saveError !== this.saveError
				for (const [key, entry] of Object.entries(m.values)) {
					// Updates of queries unwatched in the meantime would otherwise linger in the cache
					if (!this.watchCounts.has(key) && !(key in BASE_QUERIES)) continue
					let json = entry
					if (key === 'state') {
						// The zoom level changes with every zoom step; it is kept apart, so that only the zoom display updates
						const { zoom, ...state } = JSON.parse(entry) as { zoom?: number }
						if (zoom !== undefined && zoom !== this.zoom) {
							this.zoom = zoom
							changed = true
						}
						json = JSON.stringify(state)
						if (json === this.raw.get(key)) continue
					}
					this.raw.set(key, json)
					this.parsed.delete(key)
					changed = true
				}
				this.saveStatus = m.saveStatus
				this.saveError = m.saveError
				// Started once every base query answered (a failing one fails the start, see queryFailed)
				if (this.onFirstState && Object.keys(BASE_QUERIES).every((key) => this.raw.has(key))) {
					// The editor answers with an empty object if it can't describe its state
					if (this.raw.get('state') === '{}') this.startFailed?.(new Error(t('stateUnreadable')))
					else this.onFirstState()
					this.onFirstState = null
				}
				if (changed) this.changed()
				for (let i = this.settling.length - 1; i >= 0; i--) {
					if (this.settling[i].after <= m.seq) this.settling.splice(i, 1)[0].settle()
				}
				break
			}
			case 'queryFailed':
				// Without the base queries there is no editor to show
				if (!this.started && m.key in BASE_QUERIES) this.startFailed?.(new Error(t('queryFailed', m.key, m.error)))
				break
			case 'message':
				this.message(m.type, m.title, m.text)
				break
			case 'confirm':
				void this.confirmHandler(m.question).then((yes) => this.send({ t: 'confirmed', id: m.id, yes }))
				break
			case 'cursor':
				this.cursorListeners.get(m.id)?.(m.cursor)
				break
			case 'focusCanvas':
				this.focusListeners.get(m.id)?.()
				break
			case 'clipboard':
				void navigator.clipboard?.writeText(m.text).catch(() => {})
				break
			case 'decodeImage':
				decodeImage(m.url).then(
					(bitmap) => this.send({ t: 'imageDecoded', id: m.id, bitmap }, [bitmap]),
					(e: unknown) => this.send({ t: 'imageDecoded', id: m.id, error: String(e) }),
				)
				break
		}
	}

	private changed() {
		this.version++
		this.listeners.forEach((l) => l())
	}

	subscribe = (listener: Listener): (() => void) => {
		this.listeners.add(listener)
		return () => this.listeners.delete(listener)
	}

	onMessage(listener: (m: Message) => void): () => void {
		this.messageListeners.add(listener)
		// Messages from before the page listened, e.g. a project list that couldn't be read while starting
		const early = this.earlyMessages.splice(0)
		early.forEach((m) => listener(m))
		return () => this.messageListeners.delete(listener)
	}

	message(type: Message['type'], title: string, text: string) {
		const m: Message = { id: ++this.messageId, type, title, text }
		if (this.messageListeners.size === 0) this.earlyMessages.push(m)
		this.messageListeners.forEach((l) => l(m))
	}

	private readonly earlyMessages: Message[] = []

	/** ---- Calls and queries */

	/** Calls the Kotlin method at [path] (e.g. `['simulation', 'toggle']`); `['$host', …]` calls the worker host. */
	call<T = unknown>(path: string[], ...args: unknown[]): Promise<T> {
		return new Promise<T>((resolve, reject) => {
			if (this.fatalError) throw new Error(this.fatalError)
			const id = ++this.requestId
			this.inFlight++
			const done = () => this.inFlight--
			this.calls.set(id, {
				resolve: (v) => (done(), resolve(v as T)),
				reject: (e) => (done(), reject(e)),
			})
			this.send({ t: 'call', id, path, args })
		}).catch((e: unknown) => {
			// Kotlin reports its errors to the user itself; failures here are bugs or lost workers
			console.error(`${path.join('.')} failed`, e)
			throw e
		})
	}

	/**
	 * The Kotlin editor API for feature modules (`api.memory`, `api.truthTables`, …). Every method returns a promise;
	 * structured results are JSON strings. Use [query] / `useQuery` for values shown in the UI.
	 */
	readonly api: Remote<KotlinEditor> = this.remote([])

	private remote<T>(path: string[]): Remote<T> {
		const engine = this
		const cache = new Map<string, unknown>()
		const fn = (...args: unknown[]) => engine.call(path, ...args)
		return new Proxy(fn, {
			get(_, name) {
				if (typeof name !== 'string' || name === 'then') return undefined
				if (!cache.has(name)) cache.set(name, engine.remote([...path, name]))
				return cache.get(name)
			},
		}) as unknown as Remote<T>
	}

	/**
	 * Keeps the result of the Kotlin method at [path] up to date for [value], re-evaluated after every change.
	 * Returns a function that stops watching. Watches are reference-counted per path and arguments.
	 */
	watch(path: string[], args: unknown[] = []): () => void {
		const key = queryKey(path, args)
		const count = this.watchCounts.get(key) ?? 0
		this.watchCounts.set(key, count + 1)
		if (count === 0) this.send({ t: 'watch', key, path, args })
		return () => {
			const n = (this.watchCounts.get(key) ?? 1) - 1
			if (n > 0) {
				this.watchCounts.set(key, n)
				return
			}
			this.watchCounts.delete(key)
			// Keep the last value for a moment, so remounting components don't flash empty
			setTimeout(() => {
				if (this.watchCounts.has(key)) return
				this.send({ t: 'unwatch', key })
				this.raw.delete(key)
				this.parsed.delete(key)
			}, 1000)
		}
	}

	/** The latest parsed result of a watched query, or `undefined` before the first result arrived. */
	value<T>(path: string[], args: unknown[] = []): T | undefined {
		const key = queryKey(path, args)
		if (this.parsed.has(key)) return this.parsed.get(key) as T
		const json = this.raw.get(key)
		if (json === undefined) return undefined
		let value: unknown
		try {
			value = JSON.parse(json)
		} catch {
			value = json
		}
		this.parsed.set(key, value)
		return value as T
	}

	/** ---- Reads */

	get state(): EditorState {
		const state = this.value<Omit<EditorState, 'saveStatus'> & { saving: boolean }>(['state'])!
		const saving = state.saving || this.drafts.size > 0
		const saveStatus: SaveStatus =
			this.saveStatus === 'failed' || this.saveStatus === 'unavailable' ? this.saveStatus : saving ? 'saving' : this.saveStatus
		return this.withSaveStatus(state, saveStatus)
	}

	private stateCache: { source: unknown; status: SaveStatus; state: EditorState } | null = null

	/** Keeps the identity of the state object while nothing changed, for React. */
	private withSaveStatus(state: Omit<EditorState, 'saveStatus'>, saveStatus: SaveStatus): EditorState {
		if (this.stateCache?.source !== state || this.stateCache.status !== saveStatus) {
			this.stateCache = { source: state, status: saveStatus, state: { ...state, saveStatus } }
		}
		return this.stateCache.state
	}

	/** Whether changes may still be on their way to the browser's storage (including calls not yet processed). */
	get hasPendingChanges(): boolean {
		return this.inFlight > 0 || this.saveStatus !== 'saved' || this.state.saveStatus === 'saving'
	}

	/** Text typed into fields and not committed yet, by field, with the function that commits it. */
	private readonly drafts = new Map<object, () => void>()

	/**
	 * Registers the uncommitted text of a field ([owner]) with the function that commits it, or removes it ([commit]
	 * null). Drafts count as unsaved changes and are committed by [flush], e.g. before the page is closed.
	 */
	setDraft(owner: object, commit: (() => void) | null) {
		const had = this.drafts.size > 0
		if (commit) this.drafts.set(owner, commit)
		else this.drafts.delete(owner)
		if (had !== this.drafts.size > 0) this.changed()
	}

	/** Calls [listener] if the engine worker crashes; pending and later calls fail then. */
	onFatal(listener: (message: string) => void): () => void {
		this.fatalListeners.add(listener)
		return () => this.fatalListeners.delete(listener)
	}

	private fail(message: string) {
		if (this.startFailed) {
			this.startFailed(new Error(message))
			return
		}
		if (this.fatalError) return
		this.fatalError = message
		console.error('Engine failed:', message)
		const error = new Error(message)
		for (const call of this.calls.values()) call.reject(error)
		this.calls.clear()
		this.settling.length = 0
		this.fatalListeners.forEach((l) => l(message))
	}

	/** Why saving failed, if it did. */
	get saveErrorMessage(): string | null {
		return this.saveError
	}

	get palette(): PaletteNode[] {
		return this.value<PaletteNode[]>(['palette']) ?? NONE
	}

	/** All items of the open project (circuits, truth tables, …), or null without project. */
	get items(): ProjectNode[] | null {
		return this.value<ProjectNode[] | null>(['items']) ?? null
	}

	get properties(): PropertySheet | null {
		return this.value<PropertySheet | null>(['properties']) ?? null
	}

	get projects(): ProjectEntry[] {
		return this.value<ProjectEntry[]>(['projects']) ?? NONE
	}

	/** ---- Canvases */

	attach(canvas: OffscreenCanvas, binding: CanvasBinding, metrics: CanvasMetrics): number {
		const id = ++this.canvasId
		this.send({ t: 'canvas', id, canvas, binding, ...metrics }, [canvas])
		return id
	}

	resize(id: number, metrics: CanvasMetrics) {
		this.send({ t: 'resize', id, ...metrics })
	}

	input(id: number, event: InputEvent) {
		this.send({ t: 'input', id, event })
	}

	focus(id: number, focused: boolean) {
		this.send({ t: 'focus', id, focused })
	}

	detach(id: number) {
		this.send({ t: 'disposeCanvas', id })
	}

	onCursor(id: number, listener: ((cursor: string) => void) | null) {
		if (listener) this.cursorListeners.set(id, listener)
		else this.cursorListeners.delete(id)
	}

	onFocusRequest(id: number, listener: (() => void) | null) {
		if (listener) this.focusListeners.set(id, listener)
		else this.focusListeners.delete(id)
	}

	showSymbol(symbol: boolean) {
		void this.api.showSymbol(symbol)
	}

	/** ---- Editing */

	perform(action: ActionName): Promise<boolean> {
		return this.api.perform(action)
	}

	pasteText(text: string): Promise<boolean> {
		return this.api.pasteText(text)
	}

	zoomIn() {
		void this.api.zoomIn()
	}

	zoomOut() {
		void this.api.zoomOut()
	}

	zoomToFit() {
		void this.api.zoomToFit()
	}

	zoomToNormal() {
		void this.api.zoomToNormal()
	}

	navigateTo(index: number) {
		void this.api.navigateTo(index)
	}

	placeAtCenter(key: string) {
		void this.api.placeAtCenter(key)
	}

	/** Returns a PNG data URL preview of a palette item, or '' if it cannot be rendered. */
	thumbnail(key: string, width: number, height: number): Promise<string> {
		return this.api.thumbnail(key, width, height, window.devicePixelRatio || 1)
	}

	async paletteItemInfo(key: string): Promise<{ name: string; description: string } | null> {
		return JSON.parse(await this.api.paletteItemInfo(key)) as { name: string; description: string } | null
	}

	setProperty(key: string, value: unknown) {
		void this.api.setProperty(key, JSON.stringify(value))
	}

	/** Saves the open document; the files are written to IndexedDB shortly after, see [flush]. */
	save() {
		void this.api.saveNow()
	}

	/** Commits text typed into fields (see [setDraft]), e.g. before leaving the project or item it belongs to. */
	commitDrafts() {
		for (const commit of [...this.drafts.values()]) commit()
	}

	/** Commits typed text, saves the open document and writes all changes to IndexedDB now. */
	flush(): Promise<void> {
		this.commitDrafts()
		return new Promise<void>((resolve) => {
			const id = ++this.requestId
			this.calls.set(id, { resolve: () => resolve(), reject: () => resolve() })
			this.send({ t: 'flush', id })
		})
	}

	/** ---- Simulation */

	/** Starts or stops the simulation. Resolves to false if it could not start, e.g. because of design errors. */
	setSimulating(simulating: boolean): Promise<boolean> {
		return this.api.setSimulating(simulating)
	}

	togglePause() {
		void this.api.togglePause()
	}

	/** Runs to the [target] and pauses: through [cycles] clock cycles, to the next clock edge or to a breakpoint. */
	step(target: StepTarget = 'cycle', cycles = 1) {
		void this.api.step(target, cycles)
	}

	/** Starts the running simulation over from time 0 without leaving simulate mode. */
	restart() {
		void this.api.restart()
	}

	setSpeed(speed: number) {
		void this.api.setSpeed(speed)
	}

	/** ---- Projects & circuits */

	createProject(name: string): Promise<string> {
		return this.api.createProject(name)
	}

	/** Opens project [uuid] with circuit [circuit] (if it has one with this UUID), or else with its default circuit. */
	openProject(uuid: string, circuit?: string): Promise<void> {
		return circuit === undefined ? this.api.openProject(uuid) : this.api.openProject(uuid, circuit)
	}

	renameProject(uuid: string, name: string) {
		void this.api.renameProject(uuid, name)
	}

	deleteProject(uuid: string): Promise<void> {
		return this.api.deleteProject(uuid)
	}

	/** Copies a project as new project [name]; returns the copy's UUID. */
	duplicateProject(uuid: string, name: string): Promise<string> {
		return this.api.duplicateProject(uuid, name)
	}

	/**
	 * Exports a stored project (the open one is saved first) as JSON; [withData] includes the contents of its
	 * non-volatile parts, for copies kept in the browser (e.g. to undo deleting it), not for files.
	 */
	exportProject(uuid: string, withData = false): Promise<string> {
		return this.api.exportProject(uuid, withData)
	}

	/** Imports a project exported by [exportProject]; resolves to its UUID, or the error why it can't be imported. */
	async importProject(json: string): Promise<{ uuid?: string; error?: string }> {
		return JSON.parse((await this.api.importProject(json)) || '{}') as { uuid?: string; error?: string }
	}

	/** System libraries and whether the open project uses them. */
	async libraries(): Promise<LibraryEntry[]> {
		return JSON.parse(await this.api.libraries()) as LibraryEntry[]
	}

	addLibrary(uuid: string) {
		void this.api.addLibrary(uuid)
	}

	removeLibrary(uuid: string) {
		void this.api.removeLibrary(uuid)
	}

	createCircuit(name: string, type: 'digital' | 'analog') {
		void this.api.createCircuit(name, type)
	}

	openItem(uuid: string) {
		void this.api.openItem(uuid)
	}

	renameItem(uuid: string, name: string) {
		void this.api.renameItem(uuid, name)
	}

	duplicateCircuit(uuid: string) {
		void this.api.duplicateCircuit(uuid)
	}

	deleteItem(uuid: string) {
		void this.api.deleteItem(uuid)
	}

	closeDialog() {
		void this.api.closeDialog()
	}

	/** Asks the worker to re-evaluate the watched queries. */
	refresh() {
		void this.call(['$host', 'noop'])
	}

	setDefaultCircuit(uuid: string) {
		void this.api.setDefaultCircuit(uuid)
	}

	/** ---- Samples */

	/** Names and descriptions of the bundled sample projects, sorted by name; empty until the engine started. */
	private samples: SampleEntry[] = []
	private sampleList: SampleInfo[] | null = null

	/** The bundled sample projects in the UI language, by name. */
	get sampleInfos(): SampleInfo[] {
		if (!this.sampleList && this.samples.length) this.sampleList = sampleInfos(this.samples)
		return this.sampleList ?? NONE
	}

	/** The UUIDs of the samples whose files are stored for offline use (see sw-template.js). */
	async offlineSamples(): Promise<Set<string>> {
		const cache = typeof caches === 'undefined' ? null : await caches.open('antares-samples').catch(() => null)
		const stored = await Promise.all(
			this.sampleInfos.map(async (s) => ((await cache?.match(`${DATA_URL}/samples/${s.uuid}.json`)) ? s.uuid : null)),
		)
		return new Set(stored.filter((uuid) => uuid !== null))
	}

	/** Fetches a sample project and imports it as an editable project. Returns the project UUID. */
	importSample(uuid: string): Promise<string> {
		return this.call<string>(['$host', 'importSample'], uuid)
	}

	/** ---- Preferences */

	setConnectMethod(method: ConnectMethod) {
		void this.api.setConnectMethod(method)
	}

	/** ---- Appearance */

	setDark(dark: boolean) {
		void this.api.setDark(dark)
	}
}

function sampleInfos(samples: SampleEntry[]): SampleInfo[] {
	return samples
		.map(({ uuid, name, description, circuits, de }) => {
			const text = language === 'de' && de ? de : { name, description }
			const count = t('circuits', circuits.length)
			return { uuid, name: text.name, description: text.description ? `${text.description} · ${count}` : count }
		})
		.sort((a, b) => a.name.localeCompare(b.name, locale))
}

/** Decodes an image for the worker, which can't decode SVGs itself. */
async function decodeImage(url: string): Promise<ImageBitmap> {
	const image = new Image()
	image.crossOrigin = 'anonymous'
	image.src = url
	await image.decode()
	const { dataUrlMimeType, svgSize } = await import('./dataUrl')
	const svg = url.startsWith('data:') && dataUrlMimeType(url) === 'image/svg+xml' ? svgSize(url) : null
	if (!svg) return createImageBitmap(image)
	// SVGs: rasterize at the size the editor assumes for them (browsers report 300×150 for SVGs with only a viewBox,
	// and createImageBitmap rejects them), oversampled so they stay sharp when zoomed in. The canvas draws images at
	// the size Kotlin's ImageSizes reads from the data, not at the bitmap's size
	const scale = Math.min(3, 4096 / Math.max(svg.width, svg.height))
	const canvas = new OffscreenCanvas(Math.max(1, Math.round(svg.width * scale)), Math.max(1, Math.round(svg.height * scale)))
	canvas.getContext('2d')!.drawImage(image, 0, 0, canvas.width, canvas.height)
	return canvas.transferToImageBitmap()
}

export const engine = new Engine()

// Exposed for debugging, browser tests, and benchmarks
if (import.meta.env.DEV || new URLSearchParams(location.search).has('debug')) {
	;(window as unknown as { engine: Engine }).engine = engine
}
