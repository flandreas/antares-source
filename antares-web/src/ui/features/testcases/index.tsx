// Test cases, scenarios and use cases of the open circuit, shown as inspector tabs.
import { t } from '../../../i18n/en/testcases'
import { circuitPanels, lazyComponent, register } from '../registry'
import './testcases.css'

const TestsPanel = lazyComponent(() => import('./TestsPanel').then((m) => m.TestsPanel))
const ScenariosPanel = lazyComponent(() => import('./ScenariosPanel').then((m) => m.ScenariosPanel))

// Getters: the labels are looked up when the tabs are shown
register(
	circuitPanels,
	(p) => p.id,
	{
		id: 'tests',
		get label() {
			return t('tests')
		},
		component: TestsPanel,
	},
	{
		id: 'scenarios',
		get label() {
			return t('scenarios')
		},
		component: ScenariosPanel,
	},
)
