// Messages between the page (React UI) and the engine worker (Kotlin editor, simulation and drawing).

import type { SaveStatus } from './fileStore'

/** Input forwarded from a canvas on the page, with the properties of DOM events that the Kotlin canvas reads. */
export interface InputEvent {
	type: string
	/** CSS pixels relative to the canvas */
	offsetX?: number
	offsetY?: number
	button?: number
	buttons?: number
	detail?: number
	shiftKey?: boolean
	ctrlKey?: boolean
	altKey?: boolean
	metaKey?: boolean
	key?: string
	code?: string
	repeat?: boolean
	deltaX?: number
	deltaY?: number
	/** `antares-zoom` */
	factor?: number
	/** `antares-pan`, in CSS pixels */
	dx?: number
	dy?: number
	/** Drag events: the HTML drag data types */
	dataTransfer?: { types: string[] }
	/** Mouse events made from touch input (see canvasHost's touchInput) */
	touch?: boolean
}

/** Where a canvas gets bound in the Kotlin editor: the path of a bind method and arguments before the surface. */
export interface CanvasBinding {
	path: string[]
	args: unknown[]
}

export interface CanvasMetrics {
	cssWidth: number
	cssHeight: number
	/** CSS pixels at the top and left covered by page controls (kept clear when zooming to fit) */
	topInset: number
	leftInset: number
	/** Where the canvas is on the page (CSS pixels): the view stays in place on the screen when it moves */
	pageLeft: number
	pageTop: number
	dpr: number
}

export type EngineChoice = 'auto' | 'wasm' | 'js'

/** A bundled sample project, as listed in `data/index.json` (see scripts/prepare-data.mjs). */
export interface SampleEntry {
	uuid: string
	circuits: string[]
	name: string
	description: string
	/** The German name and description, if the sample has them */
	de?: { name: string; description: string }
}

/** `data/index.json`: the bundled libraries and samples with their circuit files. */
export interface DataIndex {
	system: Array<{ uuid: string; circuits: string[] }>
	samples: SampleEntry[]
}
export type EngineKind = 'wasm' | 'js'

/** The language and display preferences the engine starts with (see settings.ts). */
export interface EngineSettings {
	language: 'en' | 'de'
	/** Kotlin property key to value */
	preferences: Record<string, string>
}

export type ToWorker =
	| { t: 'start'; dark: boolean; settings: EngineSettings; dataUrl: string; wasmDir: string; engine: EngineChoice }
	| { t: 'call'; id: number; path: string[]; args: unknown[] }
	| { t: 'watch'; key: string; path: string[]; args: unknown[] }
	| { t: 'unwatch'; key: string }
	| ({ t: 'canvas'; id: number; canvas: OffscreenCanvas; binding: CanvasBinding } & CanvasMetrics)
	| ({ t: 'resize'; id: number } & CanvasMetrics)
	| { t: 'input'; id: number; event: InputEvent }
	| { t: 'focus'; id: number; focused: boolean }
	| { t: 'disposeCanvas'; id: number }
	| { t: 'confirmed'; id: number; yes: boolean }
	| { t: 'imageDecoded'; id: number; bitmap?: ImageBitmap; error?: string }
	| { t: 'flush'; id: number }
	| { t: 'suspendFiles' }

export type FromWorker =
	| { t: 'started'; engine?: EngineKind; samples?: SampleEntry[]; error?: string }
	/** [after]: the number of the update that carries the call's effects; the page resolves the call once it applied it */
	| { t: 'result'; id: number; value?: unknown; error?: string; after?: number }
	/** Changed results of watched queries (JSON strings as returned by Kotlin), and the save status; numbered */
	| { t: 'update'; seq: number; values: Record<string, string>; saveStatus: SaveStatus; saveError: string | null }
	/** A watched query threw; it's left out of updates until it succeeds again */
	| { t: 'queryFailed'; key: string; error: string }
	| { t: 'message'; type: 'info' | 'success' | 'warning' | 'error'; title: string; text: string }
	| { t: 'confirm'; id: number; question: string }
	| { t: 'cursor'; id: number; cursor: string }
	| { t: 'focusCanvas'; id: number }
	| { t: 'clipboard'; text: string }
	| { t: 'decodeImage'; id: number; url: string }
