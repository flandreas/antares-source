// Editor commands with their shortcuts, shared by menus, the keyboard handler and the shortcut overview.
import { engine } from '../core/engine'
import type { ActionName, EditorState } from '../core/types'
import { bottomPanel } from './features/analysis/store'
import { isMac } from './hooks'
import { t, type en } from '../i18n/en/menus'
import { showToast } from './Toasts'
import { newCircuit } from './projectActions'

export interface Command {
	id: string
	/** The translated name (looked up on each read) */
	readonly label: string
	group: 'Edit' | 'Arrange' | 'View' | 'Simulation' | 'General'
	/** e.g. "Mod+Shift+Z"; "Mod" is ⌘ on macOS and Ctrl elsewhere. */
	shortcut?: string
	/** Additional shortcuts that trigger the command but are not displayed. */
	altShortcuts?: string[]
	enabled: (s: EditorState) => boolean
	/**
	 * Whether the engine checks [enabled] itself when the command runs. Shortcuts then run it without checking the page's
	 * last known state, which lags behind a click or Select all a moment before.
	 */
	checkedByEngine?: boolean
	run: () => void
}

type CommandId = keyof typeof en

const action = (id: ActionName & CommandId, group: Command['group'], shortcut?: string, altShortcuts?: string[]): Command => ({
	id,
	get label() {
		return t(id)
	},
	group,
	shortcut,
	altShortcuts,
	enabled: (s) => s.mode === 'edit' && s.actions[id],
	checkedByEngine: true,
	run: () => engine.perform(id),
})

const editing = (s: EditorState) => s.mode === 'edit' && !!s.circuit

/**
 * A step before the editor's undo history, which Undo takes once that history is used up, e.g. restoring an earlier
 * version of the circuit (which starts a new history). Set by the feature that made the step.
 */
export const undoBefore: { current: HistoryStep | null } = { current: null }

/** A step after the editor's redo history, which Redo takes once that history is used up, e.g. redoing a restore. */
export const redoAfter: { current: HistoryStep | null } = { current: null }

export interface HistoryStep {
	available: (s: EditorState) => boolean
	run: () => void
}

const canUndoBefore = (s: EditorState) => !s.document && !s.actions.undo && !!undoBefore.current?.available(s)
const canRedoAfter = (s: EditorState) => !s.document && !s.actions.redo && !!redoAfter.current?.available(s)

export const commands: Command[] = [
	{
		id: 'undo',
		get label() {
			return t('undo')
		},
		group: 'Edit',
		shortcut: 'Mod+Z',
		// Documents (truth tables, …) have no drawing view, so the editor's command manager decides
		enabled: (s) => s.mode === 'edit' && (s.document ? s.canUndo : s.actions.undo || canUndoBefore(s)),
		run: () => (canUndoBefore(engine.state) ? undoBefore.current!.run() : engine.api.undo()),
	},
	{
		id: 'redo',
		get label() {
			return t('redo')
		},
		group: 'Edit',
		shortcut: 'Mod+Shift+Z',
		altShortcuts: ['Mod+Y'],
		enabled: (s) => s.mode === 'edit' && (s.document ? s.canRedo : s.actions.redo || canRedoAfter(s)),
		run: () => (canRedoAfter(engine.state) ? redoAfter.current!.run() : engine.api.redo()),
	},
	action('cut', 'Edit', 'Mod+X'),
	action('copy', 'Edit', 'Mod+C'),
	action('paste', 'Edit', 'Mod+V'),
	action('duplicate', 'Edit', 'Mod+D'),
	action('delete', 'Edit', isMac ? 'Backspace' : 'Delete', ['Delete', 'Backspace']),
	action('selectAll', 'Edit', 'Mod+A'),
	action('rotateRight', 'Arrange', 'R'),
	action('rotateLeft', 'Arrange', 'Shift+R'),
	action('toFront', 'Arrange', 'Mod+]'),
	action('toBack', 'Arrange', 'Mod+['),
	action('group', 'Arrange', 'Mod+G'),
	action('ungroup', 'Arrange', 'Mod+Shift+G'),
	{
		id: 'zoomIn',
		get label() {
			return t('zoomIn')
		},
		group: 'View',
		shortcut: 'Mod+=',
		altShortcuts: ['Mod++'],
		enabled: (s) => !!s.circuit,
		run: () => engine.zoomIn(),
	},
	{
		id: 'zoomOut',
		get label() {
			return t('zoomOut')
		},
		group: 'View',
		shortcut: 'Mod+-',
		enabled: (s) => !!s.circuit,
		run: () => engine.zoomOut(),
	},
	{
		id: 'zoomFit',
		get label() {
			return t('zoomFit')
		},
		group: 'View',
		shortcut: 'Mod+0',
		altShortcuts: ['Shift+1'],
		enabled: (s) => !!s.circuit,
		run: () => engine.zoomToFit(),
	},
	{
		id: 'zoomSelection',
		get label() {
			return t('zoomSelection')
		},
		group: 'View',
		shortcut: 'Shift+2',
		enabled: (s) => !!s.circuit && !s.document && s.selectionCount > 0,
		run: () => void engine.api.zoomToSelection(),
	},
	{
		id: 'zoomNormal',
		get label() {
			return t('zoomNormal')
		},
		group: 'View',
		shortcut: 'Shift+0',
		enabled: (s) => !!s.circuit,
		run: () => engine.zoomToNormal(),
	},
	{
		id: 'toggleSymbol',
		get label() {
			return t('toggleSymbol')
		},
		group: 'View',
		shortcut: 'Mod+Alt+S',
		enabled: editing,
		run: () => engine.showSymbol(engine.state.view !== 'symbol'),
	},
	{
		id: 'simulate',
		get label() {
			return t('simulate')
		},
		group: 'Simulation',
		shortcut: 'Mod+Enter',
		// The desktop's Ctrl+R, on Macs only: elsewhere it is the browsers' reload
		altShortcuts: isMac ? ['Ctrl+R'] : [],
		enabled: (s) => !!s.circuit,
		run: () => (engine.state.mode === 'simulate' ? void engine.setSimulating(false) : void startSimulation()),
	},
	{
		id: 'pause',
		get label() {
			return t('pause')
		},
		group: 'Simulation',
		// Not a plain letter: while simulating, letters also go to keyboard components in the circuit
		shortcut: 'Mod+P',
		enabled: (s) => s.mode === 'simulate',
		run: () => engine.togglePause(),
	},
	{
		id: 'restart',
		get label() {
			return t('restart')
		},
		group: 'Simulation',
		shortcut: 'Mod+Shift+Enter',
		enabled: (s) => s.mode === 'simulate',
		run: () => engine.restart(),
	},
	{
		id: 'step',
		get label() {
			return t('step')
		},
		group: 'Simulation',
		shortcut: 'Mod+.',
		enabled: (s) => s.mode === 'simulate',
		run: () => engine.step(),
	},
	{
		id: 'stepEdge',
		get label() {
			return t('stepEdge')
		},
		group: 'Simulation',
		enabled: (s) => s.mode === 'simulate',
		run: () => engine.step('edge'),
	},
	{
		id: 'newCircuit',
		get label() {
			return t('newCircuit')
		},
		group: 'General',
		// Mod+N opens a browser window and can't be taken over
		shortcut: 'Alt+N',
		enabled: (s) => !!s.project && s.mode === 'edit',
		run: () => void newCircuit(),
	},
	{
		id: 'save',
		get label() {
			return t('save')
		},
		group: 'General',
		shortcut: 'Mod+Shift+S',
		altShortcuts: ['Mod+S'],
		enabled: () => true,
		run: async () => {
			await engine.flush()
			if (engine.state.saveStatus === 'unavailable') engine.message('warning', '', t('storageUnavailable'))
			else if (engine.hasPendingChanges) engine.message('warning', '', t('notSavedYet'))
			else engine.message('success', '', t('allSaved'))
		},
	},
]

export const command = (id: string): Command => commands.find((c) => c.id === id)!

/** Returns whether a keyboard event matches a shortcut like "Mod+Shift+Z" ("Mod" is ⌘ on macOS, Ctrl elsewhere). */
export function matches(e: KeyboardEvent, shortcut: string): boolean {
	const parts = shortcut.split('+')
	let key = parts.pop()!
	if (key === '') {
		// "Mod++" means the "+" key
		parts.pop()
		key = '+'
	}
	const wantMod = parts.includes('Mod')
	const wantCtrl = parts.includes('Ctrl')
	if (wantMod !== (isMac ? e.metaKey : e.ctrlKey)) return false
	if (isMac && wantCtrl !== e.ctrlKey) return false
	if (!isMac && wantCtrl && !e.ctrlKey) return false
	if (parts.includes('Alt') !== e.altKey) return false
	// Shift is part of symbols like "+" or "]" on many layouts, so it only matters for letters and named keys
	const isSymbol = key.length === 1 && !/[a-z0-9]/i.test(key)
	if (!isSymbol && parts.includes('Shift') !== e.shiftKey) return false
	const pressed = e.code.startsWith('Key') ? e.code.slice(3) : e.code.startsWith('Digit') ? e.code.slice(5) : e.key
	return pressed.toLowerCase() === key.toLowerCase() || e.key === key
}

/** Starts the simulation, or shows why it can't start: design errors are listed under Issues. */
export async function startSimulation(): Promise<void> {
	if (await engine.setSimulating(true)) return
	bottomPanel.show('issues')
	showToast({ type: 'error', title: t('cantStart'), text: t('fixDesignErrors') })
}
