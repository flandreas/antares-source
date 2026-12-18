// Editing tools: the drawing tools strip on the canvas, grid and snap options in the View menu, and editing actions
// in the Edit menu and the canvas context menu (gate types, select next/previous, stacking order, extracting
// sub-circuits, sub-circuit symbols, port renaming), mirroring the desktop's menus and toolbars.
import { Code, Combine, PenTool, RotateCcw, TextCursorInput } from 'lucide-react'
import { engine } from '../../../core/engine'
import type { EditorState } from '../../../core/types'
import { dialogs } from '../../Dialogs'
import { command } from '../../commands'
import type { MenuEntry } from '../../Menu'
import { keepVersion } from '../history'
import { appMenuContributions, canvasContextActions, canvasOverlays, register, shortcutDocs, type DocumentEditorProps } from '../registry'
import { toolsApi, useToolsState, type ToolsState } from './api'

const toolDialogs = () => import('./dialogs')
const editSubCircuitSymbol = async () => (await toolDialogs()).editSubCircuitSymbol()
const renamePorts = async () => (await toolDialogs()).renamePorts()
const showEmbedCode = async () => (await toolDialogs()).showEmbedCode()
import { toolInfo, ToolStrip, useToolShortcuts } from './ToolStrip'
import './tools.css'

/** The tools state while a circuit is edited (not while simulating, in documents or in opened sub-circuits). */
function editingTools(state: EditorState, tools = toolsApi.current()): ToolsState | null {
	if (!state.circuit || state.document || state.mode !== 'edit') return null
	return tools
}

/** ---- Extracting a sub-circuit */

async function extractSubCircuit() {
	const problem = await toolsApi.extractProblem()
	if (problem) {
		engine.message('info', 'Extract as sub-circuit', problem)
		return
	}
	// One step: what happens, then the name
	const name = await dialogs.prompt({
		title: 'Extract as sub-circuit',
		message: (
			<>
				<p>The selected parts move into a new sub-circuit, which replaces them here.</p>
				<p>
					Switches in the selection become its inputs and LEDs its outputs. Wires that leave the selection are
					not connected to it, so include the switches and LEDs you want as pins.
				</p>
				<p className="tools-note">
					This can’t be undone, and the circuit is saved right away. The version before it is kept under Edit › Version
					history.
				</p>
			</>
		),
		label: 'Name of the new sub-circuit',
		confirmLabel: 'Extract',
	})
	if (name === null) return
	await keepVersion('Before extracting a sub-circuit')
	void toolsApi.extract(name.trim())
}

/** ---- Menu entries */

/** "Change gate type" entries for the selected gates (desktop: a submenu of the context menu). */
function gateTypeEntries(tools: ToolsState): MenuEntry[] {
	if (tools.gateTypes.length === 0) return []
	return [
		{ heading: 'Change gate type' },
		...tools.gateTypes.map(
			(t): MenuEntry => ({ label: t.label, checked: t.current, onSelect: () => void toolsApi.changeGateType(t.id) }),
		),
	]
}

function subCircuitEntries(tools: ToolsState): MenuEntry[] {
	const entries: MenuEntry[] = []
	if (tools.editSymbol) {
		entries.push({ label: 'Edit symbol of this use…', icon: <PenTool size={15} />, onSelect: () => void editSubCircuitSymbol() })
		entries.push({
			label: 'Reset symbol',
			icon: <RotateCcw size={15} />,
			disabled: !tools.resetSymbol,
			onSelect: () => void toolsApi.resetSymbol(),
		})
	}
	return entries
}

const extractEntry = (tools: ToolsState): MenuEntry => ({
	label: 'Extract as sub-circuit…',
	icon: <Combine size={15} />,
	disabled: !tools.extract,
	onSelect: () => void extractSubCircuit(),
})

/** All layer order commands as one group, in the order they move things. */
const stackingEntries = (state: EditorState, tools: ToolsState): MenuEntry[] => {
	const entry = (id: string): MenuEntry => {
		const c = command(id)
		return { label: c.label, shortcut: c.shortcut, disabled: !c.enabled(state), onSelect: c.run }
	}
	return [
		entry('toFront'),
		{ label: 'Bring forward', disabled: !tools.oneUp, onSelect: () => void toolsApi.perform('oneUp') },
		{ label: 'Send backward', disabled: !tools.oneDown, onSelect: () => void toolsApi.perform('oneDown') },
		entry('toBack'),
	]
}

register(appMenuContributions.edit, (c) => c.id, {
	id: 'tools',
	entries: (state) => {
		const tools = editingTools(state)
		if (!tools) return []
		return [
			{ label: 'Select next', shortcut: 'Alt+Shift+→', disabled: !tools.selectNext, onSelect: () => void toolsApi.perform('selectNext') },
			{
				label: 'Select previous',
				shortcut: 'Alt+Shift+←',
				disabled: !tools.selectPrevious,
				onSelect: () => void toolsApi.perform('selectPrevious'),
			},
			'separator',
			...stackingEntries(state, tools),
			'separator',
			extractEntry(tools),
			...subCircuitEntries(tools),
			{
				label: 'Rename inputs and outputs…',
				icon: <TextCursorInput size={15} />,
				disabled: !tools.renamePorts || tools.target !== 'circuit',
				onSelect: () => void renamePorts(),
			},
			...(gateTypeEntries(tools).length > 0 ? (['separator', ...gateTypeEntries(tools)] as MenuEntry[]) : []),
		]
	},
})

register(appMenuContributions.view, (c) => c.id, {
	id: 'tools',
	entries: (state) => {
		const tools = editingTools(state)
		if (!tools) return []
		const gates = state.circuit?.type === 'Digital' && tools.target === 'circuit'
		return [
			{ label: 'Grid', checked: tools.grid, disabled: !tools.toolsEnabled, onSelect: () => void toolsApi.toggleGrid() },
			{ label: 'Snap to grid', checked: tools.gridSnap, disabled: !tools.toolsEnabled, onSelect: () => void toolsApi.toggleGridSnap() },
			{
				label: 'Snap to components',
				checked: tools.componentSnap,
				disabled: !tools.toolsEnabled,
				onSelect: () => void toolsApi.toggleComponentSnap(),
			},
			...(gates
				? [{ label: 'Show gates as switches', checked: tools.gateMnemonic, onSelect: () => void toolsApi.toggleGateMnemonic() }]
				: []),
		]
	},
})

register(appMenuContributions.tools, (c) => c.id, {
	id: 'tools',
	entries: (state) => {
		const tools = editingTools(state)
		if (!tools?.embed) return []
		return [{ label: 'Embed in a web page…', icon: <Code size={15} />, onSelect: () => void showEmbedCode() }]
	},
})

register(canvasContextActions, (c) => c.id, {
	id: 'tools',
	entries: (state) => {
		const tools = editingTools(state)
		if (!tools || !tools.toolsEnabled) return []
		const entries: MenuEntry[] = [...stackingEntries(state, tools)]
		if (tools.target === 'circuit') entries.push('separator', ...subCircuitEntries(tools), extractEntry(tools))
		return [...entries, 'separator', ...gateTypeEntries(tools)]
	},
})

/** ---- Canvas overlay */

function ToolsOverlay({ state }: DocumentEditorProps) {
	// Also keeps the tools state watched for the menus (see toolsApi.current)
	const tools = editingTools(state, useToolsState() ?? null)
	const shown = !!tools && state.breadcrumbs.length <= 1 && tools.target !== 'instance'
	useToolShortcuts(shown)
	if (!shown || !tools) return null
	return (
		<div className="canvas-overlay tools-overlay">
			<ToolStrip tools={tools} />
		</div>
	)
}

register(canvasOverlays, (o) => o.id, { id: 'tools', component: ToolsOverlay })

register(
	shortcutDocs,
	(d) => `${d.group}/${d.label}`,
	...Object.entries(toolInfo)
		.filter(([id]) => id !== 'label')
		.map(([id, t]) => ({ group: 'Drawing tools', label: id === 'text' ? 'Text (label in symbols)' : t.label, keys: t.shortcut })),
	{ group: 'Drawing tools', label: 'Back to selection', keys: 'Escape' },
	{ group: 'Edit', label: 'Select next', keys: 'Alt+Shift+→' },
	{ group: 'Edit', label: 'Select previous', keys: 'Alt+Shift+←' },
)
