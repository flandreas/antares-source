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
import { t } from '../../../i18n/en/tools'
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
		engine.message('info', t('extractTitle'), problem)
		return
	}
	// One step: what happens, then the name
	const name = await dialogs.prompt({
		title: t('extractTitle'),
		message: (
			<>
				<p>{t('extractIntro')}</p>
				<p>{t('extractPins')}</p>
				<p className="tools-note">{t('extractNote')}</p>
			</>
		),
		label: t('extractName'),
		confirmLabel: t('extract'),
	})
	if (name === null) return
	await keepVersion(t('extractVersion'))
	void toolsApi.extract(name.trim())
}

/** ---- Menu entries */

/** The gate types the selected gates can change to; the current one is checked but can't be chosen again. */
const gateTypes = (tools: ToolsState): MenuEntry[] =>
	tools.gateTypes.map((g) => ({ label: g.label, checked: g.current, disabled: g.current, onSelect: () => void toolsApi.changeGateType(g.id) }))

/** "Change gate type" entries for the selected gates (desktop: a submenu of the context menu). */
const gateTypeEntries = (tools: ToolsState): MenuEntry[] =>
	tools.gateTypes.length === 0 ? [] : [{ heading: t('changeGateType') }, ...gateTypes(tools)]

function subCircuitEntries(tools: ToolsState): MenuEntry[] {
	const entries: MenuEntry[] = []
	if (tools.editSymbol) {
		entries.push({ label: t('editUseSymbol'), icon: <PenTool size={15} />, onSelect: () => void editSubCircuitSymbol() })
		entries.push({
			label: t('resetSymbol'),
			icon: <RotateCcw size={15} />,
			disabled: !tools.resetSymbol,
			onSelect: () => void toolsApi.resetSymbol(),
		})
	}
	return entries
}

const extractEntry = (tools: ToolsState): MenuEntry => ({
	label: t('extractMenu'),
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
		{ label: t('bringForward'), disabled: !tools.oneUp, onSelect: () => void toolsApi.perform('oneUp') },
		{ label: t('sendBackward'), disabled: !tools.oneDown, onSelect: () => void toolsApi.perform('oneDown') },
		entry('toBack'),
	]
}

register(appMenuContributions.edit, (c) => c.id, {
	id: 'tools',
	entries: (state) => {
		const tools = editingTools(state)
		if (!tools) return []
		return [
			{ label: t('selectNext'), shortcut: 'Alt+Shift+→', disabled: !tools.selectNext, onSelect: () => void toolsApi.perform('selectNext') },
			{
				label: t('selectPrevious'),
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
				label: t('renamePorts'),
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
			{ label: t('grid'), checked: tools.grid, disabled: !tools.toolsEnabled, onSelect: () => void toolsApi.toggleGrid() },
			{ label: t('snapToGrid'), checked: tools.gridSnap, disabled: !tools.toolsEnabled, onSelect: () => void toolsApi.toggleGridSnap() },
			{
				label: t('snapToComponents'),
				checked: tools.componentSnap,
				disabled: !tools.toolsEnabled,
				onSelect: () => void toolsApi.toggleComponentSnap(),
			},
			...(gates
				? [{ label: t('gatesAsSwitches'), checked: tools.gateMnemonic, onSelect: () => void toolsApi.toggleGateMnemonic() }]
				: []),
		]
	},
})

register(appMenuContributions.tools, (c) => c.id, {
	id: 'tools',
	entries: (state) => {
		const tools = editingTools(state)
		if (!tools?.embed) return []
		return [{ label: t('embed'), icon: <Code size={15} />, onSelect: () => void showEmbedCode() }]
	},
})

register(canvasContextActions, (c) => c.id, {
	id: 'tools',
	entries: (state) => {
		const tools = editingTools(state)
		if (!tools || !tools.toolsEnabled) return []
		// Less frequent groups open in place, so the menu stays short
		const entries: MenuEntry[] = [{ label: t('arrange'), children: stackingEntries(state, tools) }]
		if (tools.gateTypes.length > 0) entries.push({ label: t('changeGateType'), children: gateTypes(tools) })
		if (tools.target === 'circuit') entries.push('separator', ...subCircuitEntries(tools), extractEntry(tools))
		return entries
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

// Labels are getters and the entries are keyed without them: messages can't be looked up while modules load
register(
	shortcutDocs,
	(d) => `${d.group}/${d.keys}`,
	...Object.entries(toolInfo)
		.filter(([id]) => id !== 'label')
		.map(([id, info]) => ({
			group: 'Drawing tools',
			get label() {
				return id === 'text' ? t('toolTextInSymbols') : t(info.label)
			},
			keys: info.shortcut,
		})),
	{
		group: 'Drawing tools',
		get label() {
			return t('backToSelection')
		},
		keys: 'Escape',
	},
	{
		group: 'Edit',
		get label() {
			return t('selectNext')
		},
		keys: 'Alt+Shift+→',
	},
	{
		group: 'Edit',
		get label() {
			return t('selectPrevious')
		},
		keys: 'Alt+Shift+←',
	},
)
