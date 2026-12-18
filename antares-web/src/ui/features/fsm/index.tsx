// Finite state machines: "New state machine…", the FSM editor and its inspector.
import { Workflow } from 'lucide-react'
import { documentEditors, documentInspectors, lazyComponent, newItemActions, register } from '../registry'
import { newStateMachine } from './actions'
import './fsm.css'
import { t } from '../../../i18n/en/fsm'

const FsmEditor = lazyComponent(() => import('./FsmEditor').then((m) => m.FsmEditor))
const FsmInspector = lazyComponent(() => import('./FsmInspector').then((m) => m.FsmInspector))

// Keyed by the action, as labels are translated only when shown
register(newItemActions, (a) => a.id, {
	id: 'fsm',
	get label() {
		return t('newStateMachine')
	},
	icon: <Workflow size={15} />,
	run: newStateMachine,
})
documentEditors.fsm = FsmEditor
documentInspectors.fsm = FsmInspector
