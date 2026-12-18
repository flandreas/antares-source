// Truth tables, boolean expressions, circuit analysis and synthesis.
import { ScanSearch, Sigma, Table2 } from 'lucide-react'
import { documentEditors, documentInspectors, lazyComponent, newItemActions, projectMenuActions, register } from '../registry'
import './truthtable.css'

const dialogs = () => import('./dialogs')
const newTruthTable = async () => (await dialogs()).newTruthTable()
const newExpression = async () => (await dialogs()).newExpression()
const analyseCircuit = async () => (await dialogs()).analyseCircuit()
const TruthTableEditor = lazyComponent(() => import('./TruthTableEditor').then((m) => m.TruthTableEditor))
const ExpressionEditor = lazyComponent(() => import('./ExpressionEditor').then((m) => m.ExpressionEditor))
const TruthTableInspector = lazyComponent(() => import('./Inspectors').then((m) => m.TruthTableInspector))
const ExpressionInspector = lazyComponent(() => import('./Inspectors').then((m) => m.ExpressionInspector))

register(newItemActions, (a) => a.label, 
	{ label: 'Truth table…', icon: <Table2 size={15} />, run: newTruthTable },
	{ label: 'Boolean expressions…', icon: <Sigma size={15} />, run: newExpression },
)
register(projectMenuActions, (a) => a.label, {
	label: 'Analyze circuit…',
	icon: <ScanSearch size={15} />,
	enabled: (s) => !!s.circuit && s.circuit.type === 'Digital' && !s.document,
	run: analyseCircuit,
})
documentEditors.truthTable = TruthTableEditor
documentInspectors.truthTable = TruthTableInspector
documentEditors.expression = ExpressionEditor
documentInspectors.expression = ExpressionInspector
