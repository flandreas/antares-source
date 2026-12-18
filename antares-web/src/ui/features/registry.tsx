// Extension points for feature modules (memory, truth tables, state machines, test cases, …).
// Each feature lives in its own files under `src/ui/features/` and registers itself here.
// Features register while their modules load, before the message catalogs are there (see src/i18n): labels are
// getters (`get label() { return t('…') }`), and entries are keyed by ids, never by labels.
import { lazy, Suspense, type ComponentType, type ReactNode } from 'react'
import type { EditorState, ItemKind } from '../../core/types'
import { ErrorBoundary } from '../ErrorBoundary'
import type { MenuEntry } from '../Menu'

export interface DocumentEditorProps {
	state: EditorState
}

export interface DialogViewProps {
	state: EditorState
	onClose: () => void
}

/** Editors for non-circuit project items, shown instead of the circuit canvas. */
export const documentEditors: Partial<Record<ItemKind, ComponentType<DocumentEditorProps>>> = {}

/** Views for documents shown in dialogs (`EditorState.dialog.kind`). */
export const dialogViews: Partial<Record<string, ComponentType<DialogViewProps>>> = {}

/** Entries of the "New" menu in the project panel. */
export interface NewItemAction {
	id: string
	label: string
	icon: ReactNode
	/** Creates and opens the item, usually after asking for a name. */
	run: () => void | Promise<void>
}

export const newItemActions: NewItemAction[] = []

/** Additional panels for the open circuit (e.g. test cases), shown as tabs in the inspector. */
export interface CircuitPanel {
	id: string
	label: string
	component: ComponentType<DocumentEditorProps>
}

export const circuitPanels: CircuitPanel[] = []

/** Additional entries for the project menu in the top bar (e.g. project properties, libraries). */
export interface ProjectMenuAction {
	id: string
	label: string
	icon: ReactNode
	enabled: (state: EditorState) => boolean
	run: () => void | Promise<void>
	/** Optional grouping for the Export menu ('circuit' vs 'project'). */
	scope?: 'circuit' | 'project'
}

export const projectMenuActions: ProjectMenuAction[] = []

/** Export actions for the open document/circuit or printable project views, shown in the dedicated Export menu. */
export const exportMenuActions: ProjectMenuAction[] = []

/** Inspector contents for open documents (the inspector shows component properties for circuits). */
export const documentInspectors: Partial<Record<ItemKind, ComponentType<DocumentEditorProps>>> = {}

/**
 * A component whose code is loaded when it is first shown, for features that aren't needed at startup. Shows nothing
 * while loading. If loading (e.g. after a deploy removed the file) or rendering fails, it shows a message with a
 * retry instead of taking the editor down; [frameClass] is the class of the element the message is shown in, for
 * components that are placed by their own class.
 */
export function lazyComponent<P extends object>(load: () => Promise<ComponentType<P>>, frameClass?: string): ComponentType<P> {
	// React keeps a failed load: a retry needs a new lazy component
	const create = () =>
		lazy(() =>
			load().then(
				(component) => ({ default: component }),
				(e: unknown) => {
					Lazy = create()
					throw e
				},
			),
		) as unknown as ComponentType<P>
	let Lazy = create()
	return function LazyComponent(props: P) {
		return (
			<ErrorBoundary frameClass={frameClass}>
				<Suspense fallback={null}>
					<Lazy {...props} />
				</Suspense>
			</ErrorBoundary>
		)
	}
}

/**
 * Adds [entries] to a registry list, replacing entries with the same key, so that modules re-evaluated by
 * hot module replacement don't register twice. [key] runs while modules load, so it must not read translated labels.
 */
export function register<T>(list: T[], key: (entry: T) => string, ...entries: T[]) {
	for (const entry of entries) {
		const index = list.findIndex((e) => key(e) === key(entry))
		if (index >= 0) list[index] = entry
		else list.push(entry)
	}
}

/** Menus of the menu bar in the top bar. */
export type AppMenuId = 'new' | 'edit' | 'view' | 'simulate' | 'tools' | 'help'

/**
 * Additional entries for the menu bar. Each contributor returns the entries to show for the current state
 * (use `'separator'` to start a group); contributions are shown in registration order after the built-in entries,
 * those marked [last] at the end.
 */
export const appMenuContributions: Record<AppMenuId, Array<{ id: string; entries: (state: EditorState) => MenuEntry[]; last?: boolean }>> = {
	new: [],
	edit: [],
	view: [],
	simulate: [],
	tools: [],
	help: [],
}

/** Additional entries for the canvas context menu (circuit view, edit mode), e.g. "Extract to sub-circuit". */
export const canvasContextActions: Array<{ id: string; entries: (state: EditorState) => MenuEntry[] }> = []

/** Additional overlays on the circuit canvas (e.g. a drawing tools toolbar). */
export const canvasOverlays: Array<{ id: string; component: ComponentType<DocumentEditorProps> }> = []

/**
 * Controls at the top right of the circuit canvas (e.g. the find bar). They share a row with the sub-circuit path
 * and the simulation toolbar, and move to a row of their own when the canvas is too narrow.
 */
export const canvasTopItems: Array<{ id: string; component: ComponentType<DocumentEditorProps> }> = []

/**
 * Shortcuts of feature modules, listed in the keyboard shortcuts dialog and registered by `keys`, which uses the
 * "Mod+Shift+K" notation.
 */
export const shortcutDocs: Array<{ group: string; label: string; keys: string }> = []
