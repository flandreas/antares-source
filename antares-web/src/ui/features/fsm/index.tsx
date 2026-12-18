// Finite state machines: "New state machine…", the FSM editor and its inspector.
import { Workflow } from 'lucide-react'
import { documentEditors, documentInspectors, lazyComponent, newItemActions, register } from '../registry'
import { newStateMachine } from './actions'
import './fsm.css'

const FsmEditor = lazyComponent(() => import('./FsmEditor').then((m) => m.FsmEditor))
const FsmInspector = lazyComponent(() => import('./FsmInspector').then((m) => m.FsmInspector))

register(newItemActions, (a) => a.label, { label: 'State machine…', icon: <Workflow size={15} />, run: newStateMachine })
documentEditors.fsm = FsmEditor
documentInspectors.fsm = FsmInspector
