// Typed access to the Kotlin `WebExport` API (images, waveforms and circuit bundles).
import { engine } from '../../../core/engine'

export interface ThemeInfo {
	id: string
	dark: boolean
}

export type ImportResult = { result: 'success' | 'conflict' | 'systemConflict' | 'error'; message: string }

const api = () => engine.api.exporter

export const exportApi = {
	/** The editor's themes, the current one first. */
	async themes(): Promise<ThemeInfo[]> {
		return JSON.parse(await api().themes()) as ThemeInfo[]
	},

	/** Size of the drawing including a margin, in drawing units; null if it is empty. */
	async drawingSize(): Promise<{ width: number; height: number } | null> {
		return JSON.parse(await api().drawingSize()) as { width: number; height: number } | null
	},

	/** SVG document of the shown drawing; empty if there is nothing to export. */
	svg: (theme: string, transparent: boolean): Promise<string> => api().svg(theme, transparent),

	/** `data:` URL of a raster image of the shown drawing; empty if there is nothing to export. */
	rasterImage: (width: number, height: number, maxScale: number, theme: string, transparent: boolean, type: string): Promise<string> =>
		api().rasterImage(width, height, maxScale, theme, transparent, type),

	async vcd(): Promise<{ vcd: string } | { error: string } | null> {
		return JSON.parse(await api().vcd()) as { vcd: string } | { error: string } | null
	},

	async circuitBundle(uuid: string): Promise<{ xml: string; name: string } | { error: string } | null> {
		return JSON.parse(await api().circuitBundle(uuid)) as { xml: string; name: string } | { error: string } | null
	},

	async importCircuitBundle(xml: string, name: string, replace: boolean, copySystem: boolean): Promise<ImportResult | null> {
		return JSON.parse(await api().importCircuitBundle(xml, name, replace, copySystem)) as ImportResult | null
	},
}
