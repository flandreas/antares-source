// Runs the Kotlin editor (WasmJs by default, with automatic JS fallback) in the engine worker
// and serves the page's requests (see protocol.ts).
import { FileStore } from './fileStore'
import { History } from './history'
import type { CanvasMetrics, DataIndex, EngineChoice, EngineKind, EngineSettings, FromWorker, InputEvent, ToWorker } from './protocol'

/** The `CanvasSurface` the Kotlin `CanvasJs` draws on: an OffscreenCanvas fed with input from the page. */
export interface Surface extends CanvasMetrics {
	canvas: OffscreenCanvas
	events: EventTarget
	hasFocus: boolean
	devicePixelRatio: number
	onResize: (() => void) | null
	setCursor(cursor: string): void
	focus(): void
}

/** Uniform dispatcher interface exported by both the Kotlin/WasmJs and Kotlin/JS builds. */
export interface EngineBackend {
	readonly kind: EngineKind
	createAntaresEditor(
		readFile: (path: string) => string | null,
		writeFile: (path: string, content: string) => void,
		removeFile: (path: string) => void,
		dataUrl: string,
		onChange: () => void,
		onMessage: (type: string, title: string, text: string) => void,
		onConfirm: (question: string, answer: (yes: boolean) => void) => void,
	): void
	startAntaresEditor(dark: boolean, settingsJson: string, onDone: () => void, onError: (error: string) => void): void
	callAntares(path: string, argsJson: string): string
	callAntaresAsync(
		path: string,
		argsJson: string,
		onSuccess: (result: string) => void,
		onError: (error: string) => void,
	): void
	bindAntaresCanvas(path: string, argsJson: string, surface: Surface): void
}

interface Watch {
	pathStr: string
	argsJson: string
	/** The last value sent to the page */
	last?: string
	/** Why the query failed last time, if it did */
	error?: string
}

type Post = (message: FromWorker, transfer?: Transferable[]) => void

/** How long after starting the versions of deleted projects and libraries are cleaned up, out of the way of starting. */
const ORPHAN_SWEEP_DELAY = 10_000

// Minimal Wasm feature probes for Kotlin/Wasm (WasmGC + Exception Handling).
// `(module (type (struct)))`
const WASM_GC_PROBE = new Uint8Array([0x00, 0x61, 0x73, 0x6d, 0x01, 0x00, 0x00, 0x00, 0x01, 0x03, 0x01, 0x5f, 0x00])
// `(module (type (func)) (tag (type 0)) (func (type 0) try_table end))`
const WASM_EH_PROBE = new Uint8Array([
	0x00, 0x61, 0x73, 0x6d, 0x01, 0x00, 0x00, 0x00,
	0x01, 0x04, 0x01, 0x60, 0x00, 0x00,
	0x03, 0x02, 0x01, 0x00,
	0x0d, 0x03, 0x01, 0x00, 0x00,
	0x0a, 0x08, 0x01, 0x06, 0x00, 0x1f, 0x40, 0x00, 0x0b, 0x0b,
])
// Legacy EH fallback probe (`try` / `end`)
const WASM_EH_LEGACY_PROBE = new Uint8Array([
	0x00, 0x61, 0x73, 0x6d, 0x01, 0x00, 0x00, 0x00,
	0x01, 0x04, 0x01, 0x60, 0x00, 0x00,
	0x03, 0x02, 0x01, 0x00,
	0x0d, 0x03, 0x01, 0x00, 0x00,
	0x0a, 0x07, 0x01, 0x05, 0x00, 0x06, 0x40, 0x0b, 0x0b,
])

function supportsKotlinWasm(): boolean {
	if (typeof WebAssembly !== 'object' || typeof WebAssembly.validate !== 'function') return false
	try {
		return (
			WebAssembly.validate(WASM_GC_PROBE) &&
			(WebAssembly.validate(WASM_EH_PROBE) || WebAssembly.validate(WASM_EH_LEGACY_PROBE))
		)
	} catch {
		return false
	}
}

interface WasmGlue {
	importObject: WebAssembly.Imports
	setWasmExports(exports: WebAssembly.Exports): void
}

/**
 * Loads the Kotlin/Wasm engine from [wasmDir]. Does what the Kotlin entry module `jabbah-antares.mjs` does, but
 * downloads the glue modules and the binary in parallel instead of one after another.
 */
async function loadWasmBackend(wasmDir: string): Promise<EngineBackend> {
	const options = { builtins: ['js-string'], importedStringConstants: "'" }
	const compile = WebAssembly.compileStreaming as (source: Promise<Response>, options: object) => Promise<WebAssembly.Module>
	const [glue, module] = await Promise.all([
		import(/* @vite-ignore */ `${wasmDir}jabbah-antares.import-object.mjs`) as Promise<WasmGlue>,
		compile(fetch(`${wasmDir}jabbah-antares.wasm`), options),
		// Imported by the import object; fetched in parallel instead of after it
		import(/* @vite-ignore */ `${wasmDir}jabbah-antares.js-builtins.mjs`),
	])
	// A Kotlin update that changes the glue's interface makes the engine fall back to Kotlin/JS (see loadBackend)
	if (typeof glue.setWasmExports !== 'function') throw new Error('Unexpected Kotlin/Wasm glue code')
	const instance = await WebAssembly.instantiate(module, glue.importObject)
	glue.setWasmExports(instance.exports)
	const exports = instance.exports as unknown as Omit<EngineBackend, 'kind'>
	return {
		kind: 'wasm',
		createAntaresEditor: exports.createAntaresEditor,
		startAntaresEditor: exports.startAntaresEditor,
		callAntares: exports.callAntares,
		callAntaresAsync: exports.callAntaresAsync,
		bindAntaresCanvas: exports.bindAntaresCanvas,
	}
}

async function loadJsBackend(): Promise<EngineBackend> {
	const { createJsBackend } = await import('./jsBackend')
	return createJsBackend()
}

async function loadBackend(choice: EngineChoice, wasmDir: string): Promise<EngineBackend> {
	if (choice === 'js') return loadJsBackend()
	if (choice === 'wasm') return loadWasmBackend(wasmDir)
	if (supportsKotlinWasm()) {
		try {
			return await loadWasmBackend(wasmDir)
		} catch (e) {
			console.warn('Kotlin/Wasm engine unavailable, falling back to Kotlin/JS:', e)
		}
	}
	return loadJsBackend()
}

/**
 * Answers the Kotlin translation service's requests for `<dataUrl>/translations/<bundle>_<lang>.properties` from
 * `translations-<lang>.json`, which are fetched together with the engine rather than file by file after it started.
 */
function serveTranslations(dataUrl: string, bundles: Promise<Record<string, string>>) {
	const prefix = `${dataUrl}/translations/`
	const fetchFile = globalThis.fetch.bind(globalThis)
	globalThis.fetch = async (input, init) => {
		const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url
		if (url.startsWith(prefix)) {
			const text = (await bundles.catch(() => undefined))?.[url.slice(prefix.length)]
			return text !== undefined ? new Response(text) : new Response(null, { status: 404 })
		}
		return fetchFile(input, init)
	}
}

function decodeWire(raw: string): unknown {
	if (raw === 'U') return undefined
	if (raw.startsWith('S')) return raw.slice(1)
	if (raw.startsWith('J')) return JSON.parse(raw.slice(1))
	return raw
}

function decodeWatchWire(raw: string): string {
	if (raw === 'U') return 'null'
	if (raw.startsWith('S') || raw.startsWith('J')) return raw.slice(1)
	return raw
}

export class EngineHost {
	private readonly files = new FileStore()
	private readonly history = new History()
	private backend: EngineBackend | null = null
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
	/** Timers that forget the versions of deleted projects and libraries, by folder (see `removeFiles`). */
	private readonly versionRemovals = new Map<string, ReturnType<typeof setTimeout>>()

	constructor(private readonly post: Post) {}

	handle = (message: ToWorker) => {
		switch (message.t) {
			case 'start':
				this.start(message.dark, message.settings, message.dataUrl, message.wasmDir, message.engine).then(
					(engine) => this.post({ t: 'started', engine, samples: this.index.samples }),
					(e: unknown) => this.post({ t: 'started', error: errorText(e) }),
				)
				break
			case 'call':
				void this.call(message.id, message.path, message.args)
				break
			case 'watch':
				this.watches.set(message.key, {
					pathStr: message.path.join('.'),
					argsJson: message.args.length ? JSON.stringify(message.args) : '[]',
				})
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
				surface.topInset = message.topInset
				surface.leftInset = message.leftInset
				surface.pageLeft = message.pageLeft
				surface.pageTop = message.pageTop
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
				this.guard(() => this.backend?.callAntares('saveNow', '[]'))
				// Resolved with the update that carries the new save status, so the page sees it then
				void this.files.flush().then(() => this.post({ t: 'result', id: message.id, after: this.nextUpdate() }))
				break
			case 'suspendFiles':
				this.files.suspend()
				break
		}
	}

	private async start(
		dark: boolean,
		settings: EngineSettings,
		dataUrl: string,
		wasmDir: string,
		choice: EngineChoice,
	): Promise<EngineKind> {
		this.dataUrl = dataUrl
		const json = async <T,>(name: string) => (await (await fetch(`${dataUrl}/${name}`)).json()) as T
		const languages = [...new Set(['en', settings.language])]
		serveTranslations(
			dataUrl,
			Promise.all(languages.map((l) => json<Record<string, string>>(`translations-${l}.json`))).then((all) => Object.assign({}, ...all)),
		)
		const [index, system, backend] = await Promise.all([
			json<DataIndex>('index.json'),
			json<Record<string, string>>('system.json'),
			loadBackend(choice, wasmDir),
			this.files.open(),
		])
		this.index = index
		this.files.addStatic(system)

		const g = globalThis as unknown as Record<string, unknown>
		// Workers can't decode SVGs or write the clipboard; the page does (see Kotlin ImageDecoding and Clipboard)
		g.antaresImageDecoder = (url: string) => this.decodeImage(url)
		g.antaresWriteClipboard = (text: string) => this.post({ t: 'clipboard', text })

		this.backend = backend
		backend.createAntaresEditor(
			this.files.read,
			(path, content) => {
				this.history.beforeWrite(path, this.files.read(path), content)
				this.files.write(path, content)
			},
			this.files.remove,
			dataUrl,
			() => this.scheduleUpdate(),
			(type, title, text) => this.post({ t: 'message', type: type as 'info', title, text }),
			(question, answer) => {
				const id = ++this.requestId
				this.pending.set(id, (m) => answer((m as { yes: boolean }).yes))
				this.post({ t: 'confirm', id, question })
			},
		)
		await new Promise<void>((resolve, reject) => {
			backend.startAntaresEditor(
				dark,
				JSON.stringify(settings),
				() => resolve(),
				(err) => reject(new Error(err)),
			)
		})
		this.files.onStatusChange(() => this.scheduleUpdate())
		this.removeOrphanedVersions()
		return backend.kind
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
		/** The number of circuits of each stored project, by UUID (read from their `library.xml`). */
		circuitCounts: () => {
			const counts: Record<string, number> = {}
			for (const path of this.files.list('projects/')) {
				const match = /^projects\/([^/]+)\/library\.xml$/.exec(path)
				if (match) counts[match[1]] = this.files.read(path)?.match(/<containerLibraryElement[\s>]/g)?.length ?? 0
			}
			return counts
		},
		/**
		 * Removes all user files below [prefix], e.g. of a deleted project, including files its `library.xml` no longer
		 * listed. Their versions are forgotten after [keepVersions] ms, so that undoing the deletion keeps them, unless
		 * files below [prefix] exist again by then (the undo brought them back).
		 */
		removeFiles: (prefix: string, keepVersions = 0) => {
			if (!prefix.startsWith('projects/') && !prefix.startsWith('user/')) return
			this.files.list(prefix).forEach(this.files.remove)
			// Deleting again (after undoing) restarts the time to undo
			clearTimeout(this.versionRemovals.get(prefix))
			this.versionRemovals.set(
				prefix,
				setTimeout(() => {
					this.versionRemovals.delete(prefix)
					void this.history.removeAll(prefix, () => this.isGone(prefix)).catch(() => {})
				}, keepVersions),
			)
		},
		/** Keeps the stored content of circuit file [path], which was just closed, as a version if it changed. */
		circuitLeft: (path: string) => this.history.left(path, this.files.read(path)),
		/** Keeps the stored content of circuit file [path] as a version (saving the open circuit first); returns its id. */
		keepVersion: (path: string, reason: string, name?: string) => {
			this.guard(() => this.backend?.callAntares('saveNow', '[]'))
			const content = this.files.read(path)
			return content === null ? null : this.history.add(path, content, reason, name)
		},
		/** The versions of circuit file [path], or of all circuit files below [path] if it ends with "/". */
		versions: (path: string) => (path.endsWith('/') ? this.history.listAll(path) : this.history.list(path)),
		versionContent: (id: number) => this.history.content(id),
		/** Fetches a bundled sample project and imports it as an editable project; returns the project UUID. */
		importSample: async (uuid: string) => {
			if (!this.index.samples.some((s) => s.uuid === uuid)) throw new Error('Unknown sample')
			// All files of the sample in one bundle (see scripts/prepare-data.mjs)
			const response = await fetch(`${this.dataUrl}/samples/${uuid}.json`)
			if (!response.ok) throw new Error(`${response.status} ${response.statusText}`)
			this.files.addStatic((await response.json()) as Record<string, string>)
			return decodeWire(this.backend!.callAntares('importSample', JSON.stringify([uuid])))
		},
	}

	/**
	 * Forgets the versions of projects and libraries that are gone, e.g. because the page was closed before the time
	 * to undo their deletion was over. Only once the stored files have been read: otherwise every folder looks gone.
	 */
	private removeOrphanedVersions() {
		if (!this.files.loaded) return
		setTimeout(() => {
			if (this.files.suspended) return
			void this.history
				.folders()
				.then((folders) => folders.filter((f) => this.isGone(f) && !this.versionRemovals.has(f)))
				.then((orphans) => Promise.all(orphans.map((f) => this.history.removeAll(f, () => this.isGone(f)))))
				.catch(() => {})
		}, ORPHAN_SWEEP_DELAY)
	}

	/**
	 * Whether the project or library with folder [prefix] is gone, so its versions can go too. Never in a tab that
	 * another tab took over: its files are outdated, e.g. without the projects created in the other tab.
	 */
	private isGone(prefix: string): boolean {
		return !this.files.suspended && this.files.list(prefix).length === 0
	}

	private async call(id: number, path: string[], args: unknown[]) {
		try {
			let value: unknown
			if (path[0] === '$host') {
				const method = this.hostMethods[path[1]] as (...a: unknown[]) => unknown
				value = await method(...args)
			} else {
				value = await this.invokeAsync(path, args)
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

	private invokeAsync(path: string[], args: unknown[]): Promise<unknown> {
		const backend = this.backend
		if (!backend) return Promise.reject(new Error('Engine not started'))
		const pathStr = path.join('.')
		const argsJson = args.length ? JSON.stringify(args) : '[]'
		return new Promise((resolve, reject) => {
			backend.callAntaresAsync(
				pathStr,
				argsJson,
				(raw) => {
					try {
						resolve(decodeWire(raw))
					} catch (e) {
						reject(e)
					}
				},
				(err) => reject(new Error(err)),
			)
		})
	}

	/** Coalesces change notifications and calls into one evaluation of the watched queries. */
	private scheduleUpdate() {
		if (this.updateScheduled || !this.backend) return
		this.updateScheduled = true
		setTimeout(() => {
			this.updateScheduled = false
			this.sendUpdate()
		}, 0)
	}

	private sendUpdate() {
		const backend = this.backend
		if (!backend) return
		const force = this.callsPending
		this.callsPending = false
		const values: Record<string, string> = {}
		let changed = false
		for (const [key, watch] of this.watches) {
			let value: string
			try {
				value = decodeWatchWire(backend.callAntares(watch.pathStr, watch.argsJson))
			} catch (e) {
				// Reported once per failure, not with every update
				const error = errorText(e)
				if (watch.error !== error) {
					console.error(`Query ${key} failed`, e)
					this.post({ t: 'queryFailed', key, error })
				}
				watch.error = error
				continue
			}
			watch.error = undefined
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
		let cursor = ''
		const surface: Surface = {
			canvas,
			events: new EventTarget(),
			cssWidth: message.cssWidth,
			cssHeight: message.cssHeight,
			topInset: message.topInset,
			leftInset: message.leftInset,
			pageLeft: message.pageLeft,
			pageTop: message.pageTop,
			dpr: message.dpr,
			devicePixelRatio: message.dpr,
			hasFocus: false,
			onResize: null,
			setCursor: (next) => {
				// The editor sets the cursor on every mouse move
				if (next === cursor) return
				cursor = next
				post({ t: 'cursor', id, cursor })
			},
			focus: () => post({ t: 'focusCanvas', id }),
		}
		this.surfaces.set(id, surface)
		const pathStr = binding.path.join('.')
		const argsJson = binding.args.length ? JSON.stringify(binding.args) : '[]'
		this.guard(() => this.backend?.bindAntaresCanvas(pathStr, argsJson, surface))
		this.scheduleUpdate()
	}

	/** Whether the last mouse event came from touch input, see [dispatchInput]. */
	private touchInput = false

	private dispatchInput(id: number, input: InputEvent) {
		const surface = this.surfaces.get(id)
		if (!surface) return
		// Hover tooltips are for mice: with fingers, a long press would show them along with the context menu
		const touch = input.touch === true
		if (input.type.startsWith('mouse') && touch !== this.touchInput) {
			this.touchInput = touch
			this.guard(() => this.backend?.callAntares('setTouchInput', JSON.stringify([touch])))
		}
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
