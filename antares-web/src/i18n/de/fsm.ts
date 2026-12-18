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
	shortcutSelect: 'Auswählen und verschieben',
	shortcutState: 'Zustände hinzufügen',
	shortcutTransition: 'Übergänge hinzufügen',
	shortcutBackToSelect: 'Zurück zum Auswählen',
} satisfies Translation<typeof en>
