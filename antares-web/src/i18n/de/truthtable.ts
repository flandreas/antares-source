import type { Translation } from '..'
import type { en } from '../en/truthtable'

export default {
	newTruthTable: 'Wahrheitstabelle…',
	newExpressions: 'Boolesche Ausdrücke…',
	analyseCircuit: 'Schaltung analysieren…',
	shortcutSetCells: 'Ausgewählte Ausgänge auf 0, 1 oder beliebig setzen',
	shortcutCycleCell: 'Ausgewählten Ausgang umschalten',
	shortcutExtendSelection: 'Auswahl erweitern',
	shortcutClearSelection: 'Auswahl aufheben',
} satisfies Translation<typeof en>
