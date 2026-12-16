// Runs the Kotlin editor in the engine worker and serves the page's requests (see protocol.ts).
import * as lib from 'jabbah-antares'
import { FileStore } from './fileStore'
import type { CanvasMetrics, FromWorker, InputEvent, ToWorker } from './protocol'

const web = lib.io.antarescircuit.antares.web
type KotlinEditor = InstanceType<typeof web.AntaresWebEditor>

interface DataIndex {
	system: Array<{ uuid: string; circuits: string[] }>
	samples: Array<{ uuid: string; circuits: string[] }>
}

/** The `CanvasSurface` the Kotlin `CanvasJs` draws on: an OffscreenCanvas fed with input from the page. */
interface Surface extends CanvasMetrics {
	canvas: OffscreenCanvas
	events: EventTarget
	hasFocus: boolean
	devicePixelRatio: number
	onResize: (() => void) | null
	setCursor(cursor: string): void
	focus(): void
}

interface Watch {
	path: string[]
	args: unknown[]
	/** The last value sent to the page */
	last?: string
}

type Post = (message: FromWorker, transfer?: Transferable[]) => void

export class EngineHost {
	private readonly files = new FileStore()
	private kotlin!: KotlinEditor
	private index!: DataIndex
	private dataUrl = ''
	private readonly watches = new Map<string, Watch>()
	private readonly surfaces = new Map<number, Surface>()
	private readonly pending = new Map<number, (value: unknown) => void>()
	private requestId = 0
	private updateScheduled = false
	/** Calls finished since the last update, which must be followed by an update even if nothing changed. */
	private callsPending = false
	private updateSeq = 0
	private lastSaveStatus = ''

	constructor(private readonly post: Post) {}

	handle = (message: ToWorker) => {
		switch (message.t) {
			case 'start':
				this.start(message.dark, message.dataUrl).then(
					() => this.post({ t: 'started' }),
					(e: unknown) => this.post({ t: 'started', error: errorText(e) }),
				)
				break
			case 'call':
				void this.call(message.id, message.path, message.args)
				break
			case 'watch':
				this.watches.set(message.key, { path: message.path, args: message.args })
				this.scheduleUpdate()
				break
			case 'unwatch':
				this.watches.delete(message.key)
				break
			case 'canvas':
				this.bindCanvas(message)
				break
			case 'resize': {
				const surface = this.surfaces.get(message.id)
				if (!surface) break
				surface.cssWidth = message.cssWidth
				surface.cssHeight = message.cssHeight
				surface.devicePixelRatio = surface.dpr = message.dpr
				this.guard(() => surface.onResize?.())
				break
			}
			case 'input':
				this.dispatchInput(message.id, message.event)
				break
			case 'focus': {
				const surface = this.surfaces.get(message.id)
				if (!surface) break
				surface.hasFocus = message.focused
				this.dispatchInput(message.id, { type: message.focused ? 'focus' : 'blur' })
				break
			}
			case 'disposeCanvas':
				this.surfaces.delete(message.id)
				break
			case 'confirmed':
			case 'imageDecoded':
				this.resolve(message.id, message)
				break
			case 'flush':
				this.guard(() => this.kotlin.saveNow())
				void this.files.flush().then(() => this.post({ t: 'result', id: message.id }))
				break
			case 'suspendFiles':
				this.files.suspend()
				break
		}
	}

	private async start(dark: boolean, dataUrl: string) {
		this.dataUrl = dataUrl
		const json = async <T,>(name: string) => (await (await fetch(`${dataUrl}/${name}`)).json()) as T
		const [index, system] = await Promise.all([
			json<DataIndex>('index.json'),
			json<Record<string, string>>('system.json'),
			this.files.open(),
		])
		this.index = index
		this.files.addStatic(system)

		const g = globalThis as unknown as Record<string, unknown>
		// Workers can't decode SVGs or write the clipboard; the page does (see Kotlin ImageDecoding and Clipboard)
		g.antaresImageDecoder = (url: string) => this.decodeImage(url)
		g.antaresWriteClipboard = (text: string) => this.post({ t: 'clipboard', text })

		const store = new web.WebFileStore(this.files.read, this.files.write, this.files.remove)
		this.kotlin = new web.AntaresWebEditor(
			store,
			dataUrl,
			() => this.scheduleUpdate(),
			(type, title, text) => this.post({ t: 'message', type: type as 'info', title, text }),
			(question, answer) => {
				const id = ++this.requestId
				this.pending.set(id, (m) => answer((m as { yes: boolean }).yes))
				this.post({ t: 'confirm', id, question })
			},
		)
		await this.kotlin.start(dark)
		this.files.onStatusChange(() => this.scheduleUpdate())
	}

	/** ---- Requests */

	/** Host methods, called with the path `['$host', name]`. */
	private readonly hostMethods: Record<string, (...args: never[]) => unknown> = {
		/** Does nothing; the update after every call re-evaluates the watched queries. */
		noop: () => undefined,
		/** Returns and clears the worker's debug log (`globalThis.antaresDebugLog`). */
		takeDebugLog: () => {
			const g = globalThis as Record<string, unknown>
			const log = (g.antaresDebugLog as unknown[] | undefined) ?? []
			g.antaresDebugLog = []
			return log
		},
		/** Sets a global flag in the worker, for debugging (e.g. `antaresTraceRepaints`). */
		setDebugFlag: (name: string, value: unknown) => {
			;(globalThis as Record<string, unknown>)[name] = value
		},
		/** Fetches a bundled sample project and imports it as an editable project; returns the project UUID. */
		importSample: async (uuid: string) => {
			const sample = this.index.samples.find((s) => s.uuid === uuid)
			if (!sample) throw new Error('Unknown sample')
			const base = `${this.dataUrl}/samples/${uuid}`
			await this.files.preload([
				[`samples/${uuid}/library.xml`, `${base}/library.xml`],
				...sample.circuits.map((c): [string, string] => [`samples/${uuid}/${c}.cir`, `${base}/${c}.cir`]),
			])
			return this.kotlin.importSample(uuid)
		},
	}

	private async call(id: number, path: string[], args: unknown[]) {
		try {
			let value: unknown
			if (path[0] === '$host') {
				const method = this.hostMethods[path[1]] as (...a: unknown[]) => unknown
				value = await method(...args)
			} else {
				value = await this.invoke(path, args)
			}
			this.post({ t: 'result', id, value, after: this.nextUpdate() })
		} catch (e) {
			this.post({ t: 'result', id, error: errorText(e), after: this.nextUpdate() })
		}
	}

	/**
	 * Schedules the update that publishes a call's effects and returns its number. The page resolves the call only
	 * after applying that update, so it sees the new state; calls in a burst share one update.
	 */
	private nextUpdate(): number {
		this.callsPending = true
		this.scheduleUpdate()
		return this.updateSeq + 1
	}

	/** Calls the Kotlin method at [path] (e.g. `['simulation', 'toggle']`) with [args]. */
	private invoke(path: string[], args: unknown[]): unknown {
		let target: unknown = this.kotlin
		for (let i = 0; i < path.length - 1; i++) target = (target as Record<string, unknown>)[path[i]]
		const method = (target as Record<string, unknown>)[path[path.length - 1]]
		if (typeof method !== 'function') throw new Error(`No method ${path.join('.')}`)
		return (method as (...a: unknown[]) => unknown).apply(target, args)
	}

	/** Coalesces change notifications and calls into one evaluation of the watched queries. */
	private scheduleUpdate() {
		if (this.updateScheduled || !this.kotlin) return
		this.updateScheduled = true
		setTimeout(() => {
			this.updateScheduled = false
			this.sendUpdate()
		}, 0)
	}

	private sendUpdate() {
		const force = this.callsPending
		this.callsPending = false
		const values: Record<string, string> = {}
		let changed = false
		for (const [key, watch] of this.watches) {
			let value: string
			try {
				const result = this.invoke(watch.path, watch.args)
				value = typeof result === 'string' ? result : JSON.stringify(result ?? null)
			} catch (e) {
				console.error(`Query ${key} failed`, e)
				continue
			}
			if (value !== watch.last) {
				watch.last = value
				values[key] = value
				changed = true
			}
		}
		const saveStatus = this.files.status
		const saveError = this.files.errorMessage ?? null
		const statusKey = `${saveStatus}:${saveError}`
		if (changed || force || statusKey !== this.lastSaveStatus) {
			this.lastSaveStatus = statusKey
			this.post({ t: 'update', seq: ++this.updateSeq, values, saveStatus, saveError })
		}
	}

	/** ---- Canvases */

	private bindCanvas(message: Extract<ToWorker, { t: 'canvas' }>) {
		const { id, canvas, binding } = message
		const post = this.post
		const surface: Surface = {
			canvas,
			events: new EventTarget(),
			cssWidth: message.cssWidth,
			cssHeight: message.cssHeight,
			dpr: message.dpr,
			devicePixelRatio: message.dpr,
			hasFocus: false,
			onResize: null,
			setCursor: (cursor) => post({ t: 'cursor', id, cursor }),
			focus: () => post({ t: 'focusCanvas', id }),
		}
		this.surfaces.set(id, surface)
		this.guard(() => this.invoke(binding.path, [...binding.args, surface]))
		this.scheduleUpdate()
	}

	private dispatchInput(id: number, input: InputEvent) {
		const surface = this.surfaces.get(id)
		if (!surface) return
		const event = new Event(input.type, { cancelable: true })
		for (const [k, v] of Object.entries(input)) {
			if (k !== 'type') Object.defineProperty(event, k, { value: v })
		}
		this.guard(() => surface.events.dispatchEvent(event))
	}

	/** ---- Requests to the page */

	private decodeImage(url: string): Promise<ImageBitmap> {
		return new Promise((resolve, reject) => {
			const id = ++this.requestId
			this.pending.set(id, (m) => {
				const { bitmap, error } = m as { bitmap?: ImageBitmap; error?: string }
				if (bitmap) resolve(bitmap)
				else reject(new Error(error ?? 'Cannot decode image'))
			})
			this.post({ t: 'decodeImage', id, url })
		})
	}

	private resolve(id: number, value: unknown) {
		const callback = this.pending.get(id)
		this.pending.delete(id)
		this.guard(() => callback?.(value))
		this.scheduleUpdate()
	}

	private guard(f: () => void) {
		try {
			f()
		} catch (e) {
			console.error(e)
		}
	}
}

function errorText(e: unknown): string {
	if (e instanceof Error) {
		console.error(e)
		return e.message
	}
	return String(e)
}
