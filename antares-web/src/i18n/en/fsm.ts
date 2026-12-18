import { translator, type Catalog } from '..'

export const en = {
	newStateMachine: 'State machine…',
	newStateMachineTitle: 'New state machine',
	defaultName: 'State machine',
	createStateMachine: 'Create state machine',
	cantCreateCircuit: 'Can’t create a circuit',
	cantCreateTruthTable: 'Can’t create a truth table',
	createTruthTable: 'Create truth table',
} satisfies Catalog

export const t = translator('fsm', en)
