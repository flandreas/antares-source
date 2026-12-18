// Truth tables, boolean expressions, circuit analysis and synthesis.
import { ScanSearch, Sigma, Table2 } from 'lucide-react'
import { appMenuContributions, documentEditors, documentInspectors, lazyComponent, newItemActions, register, shortcutDocs } from '../registry'
import './truthtable.css'
import { t } from '../../../i18n/en/truthtable'

const dialogs = () => import('./dialogs')
const newTruthTable = async () => (await dialogs()).newTruthTable()
const newExpression = async () => (await dialogs()).newExpression()
const analyseCircuit = async () => (await dialogs()).analyseCircuit()
const TruthTableEditor = lazyComponent(() => import('./TruthTableEditor').then((m) => m.TruthTableEditor))
const ExpressionEditor = lazyComponent(() => import('./ExpressionEditor').then((m) => m.ExpressionEditor))
const TruthTableInspector = lazyComponent(() => import('./Inspectors').then((m) => m.TruthTableInspector))
const ExpressionInspector = lazyComponent(() => import('./Inspectors').then((m) => m.ExpressionInspector))

register(
	newItemActions,
	(a) => a.id,
	{ id: 'truthTable', get label() { return t('newTruthTable') }, icon: <Table2 size={15} />, run: newTruthTable },
	{ id: 'expression', get label() { return t('newExpressions') }, icon: <Sigma size={15} />, run: newExpression },
)
register(appMenuContributions.tools, (c) => c.id, {
	id: 'analyse-circuit',
	entries: (s) => [
		{
			label: t('analyseCircuit'),
			icon: <ScanSearch size={15} />,
			disabled: !s.circuit || s.circuit.type !== 'Digital' || !!s.document,
			onSelect: () => void analyseCircuit(),
		},
	],
})
documentEditors.truthTable = TruthTableEditor
documentInspectors.truthTable = TruthTableInspector
documentEditors.expression = ExpressionEditor
documentInspectors.expression = ExpressionInspector

// Keys of the truth table grid (see TruthTableGrid); labels are getters, looked up when shown
const shortcut = (keys: string, label: () => string) => ({
	group: 'Truth table',
	get label() {
		return label()
	},
	keys,
})
register(
	shortcutDocs,
	(d) => `${d.group}/${d.keys}`,
	shortcut('0 / 1 / X', () => t('shortcutSetCells')),
	shortcut('Space', () => t('shortcutCycleCell')),
	shortcut('Shift+↑↓←→', () => t('shortcutExtendSelection')),
	shortcut('Esc', () => t('shortcutClearSelection')),
)
