// Test cases, scenarios and use cases of the open circuit, shown as inspector tabs.
import { circuitPanels, lazyComponent, register } from '../registry'
import './testcases.css'

const TestsPanel = lazyComponent(() => import('./TestsPanel').then((m) => m.TestsPanel))
const ScenariosPanel = lazyComponent(() => import('./ScenariosPanel').then((m) => m.ScenariosPanel))

register(circuitPanels, (p) => p.id, { id: 'tests', label: 'Tests', component: TestsPanel }, { id: 'scenarios', label: 'Scenarios', component: ScenariosPanel })
