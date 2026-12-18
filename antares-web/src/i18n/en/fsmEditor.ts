import { formatNumber, translator, type Catalog } from '..'

const count = (n: number, one: string, other: string) => (n === 1 ? `1 ${one}` : `${formatNumber(n)} ${other}`)

export const en = {
	editor: 'State machine editor',
	toolSelect: 'Select and move',
	toolState: 'Add state: click on the canvas',
	toolTransition: 'Add transition: drag from one state to another',
	toolWithKey: (label: string, key: string) => `${label} (${key})`,
	tools: 'State machine tools',
	toolLock: 'Keep the tool after use, to add several states or transitions in a row',
	createTruthTableTitle: 'Create a truth table implementing this state machine',
	createTruthTable: 'Create truth table',
	createCircuitTitle: 'Create a circuit implementing this state machine',
	createCircuit: 'Create circuit…',
	emptyTitle: 'Empty state machine',
	emptyEditable:
		'Pick the state tool (S) and click the canvas to add states. Then drag from state to state with the transition tool (T).',
	emptyReadOnly: 'This state machine has no states.',
	emptyHint: 'Select a state or transition to edit its name, conditions and outputs in the inspector.',
	zoomOut: 'Zoom out',
	zoomReset: 'Reset to 100%',
	zoomIn: 'Zoom in',
	zoomFit: 'Zoom to fit',
	// Inspector
	groupGeneral: 'Properties',
	groupDocumentation: 'Documentation',
	groupAppearance: 'Appearance',
	selection: 'Selection',
	state: (n: string) => `State ${n}`,
	noCommonProperties: 'No common properties.',
	summary: (states: number, transitions: number) =>
		`${count(states, 'state', 'states')} · ${count(transitions, 'transition', 'transitions')}`,
	initialStateHint: 'Exactly one state must be the initial state, with state number 0.',
	bendHint: 'Drag the middle of a transition to bend it.',
	syntax: 'Syntax',
	conditionHint:
		'Conditions test inputs: “E” (E is 1), “E=0”, combined with & and |, e.g. “E & R=0”. Without names, “0” or “1” test the input I.',
	outputHint: 'Outputs go on states (Moore) or transitions (Mealy), e.g. “1” or “A=1, B=0x2”.',
	wholeNumber: 'Please enter a whole number of at least 0.',
	validNumber: 'Please enter a valid number.',
} satisfies Catalog

export const t = translator('fsmEditor', en)
