// Typed access to the Kotlin `WebHdl` API (VHDL/Verilog export of the open circuit).
import { engine } from '../../../core/engine'

export type HdlLanguage = 'vhdl' | 'verilog'

/** Defaults and labels of the export dialog, see `WebHdl.exportInfo()`. */
export interface HdlExportInfo {
	title: string
	/** Including the dot, e.g. ".vhdl" */
	fileExtension: string
	baseName: string
	waitTime: number
	minWaitTime: number
	testcases: { id: number; name: string }[]
	labels: { testcase: string; waitTime: string; delayModel: string; baseName: string }
}

export interface HdlFile {
	name: string
	content: string
}

/** Where an export error occurred: a project circuit and, if known, the element (for `analysis.reveal`). */
export interface HdlErrorLocation {
	circuit: string
	viewId: number | null
	name: string
}

export type HdlExportResult = { files: HdlFile[] } | { error: string; location?: HdlErrorLocation | null }

export interface HdlExportOptions {
	baseName: string
	/** -1 for no test bench */
	testcaseId: number
	waitTime: number
	useDelayModel: boolean
}

export const hdlApi = {
	/** Returns `null` if no digital circuit is open. */
	async exportInfo(language: HdlLanguage): Promise<HdlExportInfo | null> {
		return JSON.parse(await engine.api.hdl.exportInfo(language)) as HdlExportInfo | null
	},

	/** Opens the circuit of [location] and selects the offending element. */
	reveal(location: HdlErrorLocation) {
		if (location.viewId === null) engine.openItem(location.circuit)
		else void engine.api.analysis.reveal(location.circuit, location.viewId)
	},

	async export(language: HdlLanguage, o: HdlExportOptions): Promise<HdlExportResult | null> {
		const json = await engine.api.hdl.export(language, o.baseName, o.testcaseId, o.waitTime, o.useDelayModel)
		return JSON.parse(json) as HdlExportResult | null
	},
}
