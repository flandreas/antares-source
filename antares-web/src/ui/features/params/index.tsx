// Parameter definitions of the open circuit, shown as inspector tab. Parameter values of placed
// sub-circuits are edited in the properties tab (Kotlin `WebPropertiesParams`).
import { circuitPanels, lazyComponent, register } from '../registry'
import './params.css'

const ParamsPanel = lazyComponent(() => import('./ParamsPanel').then((m) => m.ParamsPanel))

register(circuitPanels, (p) => p.id, { id: 'params', label: 'Params', component: ParamsPanel })
