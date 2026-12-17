// Typed access to the Kotlin `WebTools` API (drawing tools, grid/snap, gate types, sub-circuits, port renaming).
import { engine } from '../../../core/engine'
import { useQuery } from '../../hooks'

export type ToolId = 'select' | 'text' | 'label' | 'rectangle' | 'ellipse' | 'polyline' | 'quadCurve' | 'cubicCurve' | 'dilCase'

export interface GateTypeOption {
	id: string
	label: string
	current: boolean
}

export interface ToolsState {
	/** The editor the tools apply to: the circuit, its symbol, or a sub-circuit's symbol edited in a dialog. */
	target: 'circuit' | 'symbol' | 'instance'
	tools: ToolId[]
	tool: ToolId
	toolsEnabled: boolean
	grid: boolean
	gridSnap: boolean
	componentSnap: boolean
	gateMnemonic: boolean
	gateTypes: GateTypeOption[]
	selectNext: boolean
	selectPrevious: boolean
	oneUp: boolean
	oneDown: boolean
	extract: boolean
	editSymbol: boolean
	resetSymbol: boolean
	renamePorts: boolean
	embed: boolean
}

export interface CircuitPort {
	id: number
	name: string
	type: string
	input: boolean
}

export type ToolAction = 'selectNext' | 'selectPrevious' | 'oneUp' | 'oneDown'

const api = () => engine.api.tools

export const toolsApi = {
	/**
	 * The latest tools state, for menus and key handlers outside render. Available while [useToolsState] is mounted
	 * somewhere (the canvas overlay and the symbol dialog watch it).
	 */
	current: () => engine.value<ToolsState | null>(['tools', 'state']) ?? null,
	setTool: (id: ToolId) => api().setTool(id),
	toggleGrid: () => api().toggleGrid(),
	toggleGridSnap: () => api().toggleGridSnap(),
	toggleComponentSnap: () => api().toggleComponentSnap(),
	toggleGateMnemonic: () => api().toggleGateMnemonic(),
	perform: (action: ToolAction) => api().perform(action),
	changeGateType: (id: string) => api().changeGateType(id),
	extractProblem: () => api().extractProblem(),
	extract: (name: string) => api().extract(name),
	beginEditSymbol: () => api().beginEditSymbol(),
	undoSymbol: (redo: boolean) => api().undoSymbol(redo),
	endEditSymbol: (apply: boolean) => api().endEditSymbol(apply),
	resetSymbol: () => api().resetSymbol(),
	renamePort: (id: number, name: string) => api().renamePort(id, name),
	focusPort: (id: number, zoom: boolean) => api().focusPort(id, zoom),
	embedThemes: async () => JSON.parse(await api().embedThemes()) as string[],
	embedCode: (theme: string) => api().embedCode(theme),
}

export const useToolsState = () => useQuery<ToolsState | null>('tools.state')
export const useSymbolHistory = () => useQuery<{ canUndo: boolean; canRedo: boolean } | null>('tools.symbolHistory')
export const usePorts = () => useQuery<CircuitPort[]>('tools.ports')
export const useCanEditPorts = () => useQuery<boolean>('tools.canEditPorts')
