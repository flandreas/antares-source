// Shapes of the JSON data returned by the Kotlin `AntaresWebEditor`.
import type { SaveStatus } from './fileStore'

export type Mode = 'edit' | 'simulate'

export type ActionName =
	| 'undo'
	| 'redo'
	| 'cut'
	| 'copy'
	| 'paste'
	| 'duplicate'
	| 'delete'
	| 'selectAll'
	| 'rotateLeft'
	| 'rotateRight'
	| 'toFront'
	| 'toBack'
	| 'group'
	| 'ungroup'

export interface PauseReason {
	/**
	 * An issue (with "Pause on issue"), an internal error, a breakpoint, or the end of a single step: settled (no
	 * more events due) or not (no clock edge or breakpoint within the step's time)
	 */
	kind: 'issue' | 'error' | 'breakpoint' | 'step' | 'settled'
	text: string
}

/** Where a single step runs to: after the next rising clock edge, to the next clock edge, or to a breakpoint. */
export type StepTarget = 'cycle' | 'edge' | 'breakpoint'

export interface EditorState {
	mode: Mode
	paused: boolean
	/** Paused because the simulation reached a breakpoint (in single-step mode) */
	inBreakpoint: boolean
	/** Running a single step, which pauses at the next clock edge or breakpoint */
	stepping: boolean
	/** What the running or last step runs to (see `engine.step`) */
	stepTarget: StepTarget
	/** The clock cycles a running "cycle" step still has to run through */
	stepCyclesLeft: number
	/** Why the simulation paused by itself, if it did */
	pauseReason: PauseReason | null
	speed: number
	speedCategory: string
	view: 'circuit' | 'symbol'
	/** In the symbol view: the symbol was edited by hand (it isn't laid out automatically) */
	symbolManual: boolean
	/** In the symbol view: the circuit's inputs and outputs without a pin on the symbol */
	missingPins: string[]
	canUndo: boolean
	canRedo: boolean
	undoLabel: string | null
	redoLabel: string | null
	/** Increments with every document change (commands, undo, redo), see `AntaresWebEditor.state` */
	revision: number
	/** Whether all changes are stored in the browser; see `FileStore.status` */
	saveStatus: SaveStatus
	/** The open project, or the user library being edited (kind 'library') */
	project: { uuid: string; name: string; kind: 'project' | 'library' } | null
	circuit: { uuid: string; name: string; type: string; editable: boolean } | null
	breadcrumbs: string[]
	/** The sub-circuit looked into, if it's part of the project and can be opened for editing */
	subCircuit: string | null
	editable: boolean
	selectionCount: number
	componentCount: number
	actions: Record<ActionName, boolean>
	issues: number
	/** What the active tool does now, e.g. while wiring, or why it can't; `null` if no tool is active */
	toolStatus: string | null
	/** Sub-circuits opened in their own views next to the circuit */
	sideViews: SideView[]
	/** Whether the selection is a sub-circuit that can be opened in its own view */
	canOpenInSideView: boolean
	/** The non-circuit item shown in the main area, if any */
	document: OpenDocument | null
	/** A document shown in a dialog, e.g. memory contents or sub-circuit documentation */
	dialog: { kind: 'memoryContents' | 'documentation' } | null
}

export interface PaletteFolder {
	kind: 'folder'
	name: string
	/** The English name, if the UI shows another (for searching) */
	en?: string
	children: PaletteNode[]
}

export interface PaletteItem {
	kind: 'component' | 'circuit'
	key: string
	name: string
	/** The English name, if the UI shows another (for searching) */
	en?: string
	type: string
}

export type PaletteNode = PaletteFolder | PaletteItem

/** Kinds of project items. */
export type ItemKind = 'circuit' | 'truthTable' | 'fsm' | 'memory' | 'expression' | 'image'

export interface ProjectItem {
	kind: ItemKind
	/** Palette key for items that can be placed in circuits (circuits), otherwise null */
	key: string | null
	uuid: string
	name: string
	/** Graph type for circuits ("Digital" or "Analog") */
	type: string | null
	isDefault: boolean
	isOpen: boolean
}

export interface ProjectFolder {
	kind: 'folder'
	name: string
	children: ProjectNode[]
}

export type ProjectNode = ProjectItem | ProjectFolder

export interface SideView {
	id: number
	title: string
	/** CSS color linking the view to its sub-circuit in the circuit */
	color: string | null
}

/** A non-circuit project item shown in the main area. */
export interface OpenDocument {
	kind: ItemKind
	uuid: string
	name: string
	editable: boolean
}

export interface ProjectEntry {
	uuid: string
	name: string
	circuitCount?: number
}

export type PropertyType = 'text' | 'multiline' | 'boolean' | 'integer' | 'number' | 'choice' | 'color' | 'readonly'

export interface PropertyChoice {
	id: string
	label: string
	/** CSS color for color choices */
	color?: string | null
}

export interface PropertyDescriptor {
	key: string
	label: string
	type: PropertyType
	group: string
	value: string | number | boolean | null
	/** The selected items have different values (`value` is then null) */
	mixed?: boolean
	choices: PropertyChoice[] | null
	min: number | null
	max: number | null
	/** Whether the value may be left empty (null) */
	optional: boolean
}

export interface PropertySheet {
	title: string
	subtitle: string
	isCircuit: boolean
	editable: boolean
	properties: PropertyDescriptor[]
}

export interface Message {
	id: number
	type: 'info' | 'warning' | 'error' | 'success'
	title: string
	text: string
}
