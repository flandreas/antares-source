import { formatNumber, type Translation } from '..'
import type { en } from '../en/truthtableDialogs'

const count = (n: number, one: string, other: string) => (n === 1 ? `1 ${one}` : `${formatNumber(n)} ${other}`)

export default {
	cancel: 'Abbrechen',
	ok: 'OK',
	close: 'Schliessen',
	name: 'Name',
	defaultTruthTableName: 'Wahrheitstabelle',
	newTruthTableTitle: 'Neue Wahrheitstabelle',
	createTruthTable: 'Wahrheitstabelle erzeugen',
	nameExists: 'Ein Element mit diesem Namen existiert bereits.',
	inputsField: 'Eingänge (durch Kommas getrennt, bis zu 8)',
	outputsField: 'Ausgänge (durch Kommas getrennt, ! vorangestellt für invertierte)',
	newExpressionsTitle: 'Neue boolesche Ausdrücke',
	defaultExpressionsName: 'Ausdrücke',
	createExpressions: 'Ausdrücke erzeugen',
	add: 'Hinzufügen',
	columnName: (list, index) => `${list} ${index}`,
	newColumn: 'neu',
	removeColumn: (name) => `${name} entfernen`,
	remove: 'Entfernen',
	columnsTitle: 'Eingänge und Ausgänge',
	apply: 'Anwenden',
	inputs: 'Eingänge',
	outputs: 'Ausgänge',
	columnsNote: (removedInputs) =>
		`Die Werte bestehender Ausgänge bleiben erhalten.${removedInputs ? ' Von entfernten Eingängen bleiben die Zeilen erhalten, in denen sie 0 waren.' : ''} Die Änderung kann rückgängig gemacht werden.`,
	importCsvTitle: 'CSV importieren',
	import: 'Importieren',
	imported: (file) => `${file} importiert`,
	file: 'Datei',
	csvHeaders: 'Erste Zeile enthält die Spaltennamen',
	csvInputColumns: 'Zeilen enthalten die Eingangswerte',
	csvNote: (inputColumns, headers) =>
		`Werte sind 0, 1 oder X. ${inputColumns ? 'Zeilen werden anhand ihrer Eingangswerte zugeordnet.' : 'Die Zeilen werden der Reihe nach gefüllt.'} ${
			headers ? 'Spalten werden anhand ihres Namens zugeordnet.' : inputColumns ? 'Zuerst kommen die Eingänge, dann die Ausgänge.' : 'Jede Zeile enthält nur die Ausgänge.'
		}`,
	exported: (file) => `${file} exportiert`,
	circuitNameSuffix: (name) => `${name} Schaltung`,
	synthesisTitle: (source) =>
		source === 'expression' ? 'Schaltung aus Ausdrücken' : source === 'fsm' ? 'Schaltung aus Zustandsautomat' : 'Schaltung aus Wahrheitstabelle',
	createCircuit: 'Schaltung erzeugen',
	circuitExists: 'Eine Schaltung mit diesem Namen existiert bereits.',
	circuitName: 'Name der Schaltung',
	circuitType: 'Schaltungs-Typ',
	twoInputGates: 'Nur Gatter mit zwei Eingängen',
	createTestcase: 'Testfall aus Wahrheitstabelle erzeugen',
	saveTruthTableTitle: 'Wahrheitstabelle speichern',
	saveExpressionsTitle: 'Ausdrücke speichern',
	save: 'Speichern',
	saved: (name) => `«${name}» gespeichert`,
	analyseTitle: 'Schaltung analysieren',
	analysisOf: (name) => `Analyse von ${name}`,
	analysisSummary: (inputs, outputs, rows) =>
		`${count(inputs, 'Eingang', 'Eingänge')}, ${count(outputs, 'Ausgang', 'Ausgänge')}, ${formatNumber(rows)} Zeilen, berechnet durch Simulation aller Eingangskombinationen.`,
	minimizedExpressions: 'Minimierte Ausdrücke',
	saveTruthTable: 'Wahrheitstabelle speichern…',
	saveExpressions: 'Ausdrücke speichern…',
	tableName: (name) => `${name} Tabelle`,
	expressionsName: (name) => `${name} Ausdrücke`,
	noOutputs: 'Keine Ausgänge.',
} satisfies Translation<typeof en>
