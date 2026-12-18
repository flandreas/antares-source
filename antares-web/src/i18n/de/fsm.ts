import type { Translation } from '..'
import type { en } from '../en/fsm'

export default {
	newStateMachine: 'Zustandsautomat…',
	newStateMachineTitle: 'Neuer Zustandsautomat',
	defaultName: 'Zustandsautomat',
	createStateMachine: 'Zustandsautomat erzeugen',
	cantCreateCircuit: 'Schaltung kann nicht erzeugt werden',
	cantCreateTruthTable: 'Wahrheitstabelle kann nicht erzeugt werden',
	createTruthTable: 'Wahrheitstabelle erzeugen',
} satisfies Translation<typeof en>
