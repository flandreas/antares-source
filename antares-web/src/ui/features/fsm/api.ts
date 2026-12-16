// Typed access to the Kotlin `WebFsm` feature module.
import { engine } from '../../../core/engine'
import type { PropertySheet } from '../../../core/types'
import { useQuery } from '../../hooks'

export type FsmTool = 'select' | 'state' | 'transition'

/** State of the FSM editor, see `WebFsm.state()`. */
export interface FsmEditorState {
	tool: FsmTool
	toolLock: boolean
	/** Instructions of the active tool, e.g. "Drag inside target state" */
	status: string | null
	zoom: number
	states: number
	transitions: number
	selectionCount: number
	editable: boolean
}

/** The state of the FSM editor, or null while no FSM is shown; undefined until loaded. */
export function useFsmState(): FsmEditorState | null | undefined {
	return useQuery<FsmEditorState | null>('fsm.state')
}

/** Properties of the selection, or of the state machine. */
export function useFsmProperties(): PropertySheet | null | undefined {
	return useQuery<PropertySheet | null>('fsm.properties')
}

export const fsmApi = {
	get kotlin() {
		return engine.api.fsm
	},

	/** Creates a new state machine in the open project and opens it. */
	create(name: string) {
		void this.kotlin.create(name)
	},

	setProperty(key: string, value: unknown) {
		void this.kotlin.setProperty(key, JSON.stringify(value))
	},

	setTool(tool: FsmTool) {
		void this.kotlin.setTool(tool)
	},

	setToolLock(lock: boolean) {
		void this.kotlin.setToolLock(lock)
	},

	zoomBy(factor: number) {
		void this.kotlin.zoomBy(factor)
	},

	zoomToFit() {
		void this.kotlin.zoomToFit()
	},

	zoomToNormal() {
		void this.kotlin.zoomToNormal()
	},
}
