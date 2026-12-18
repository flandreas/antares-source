// Analysis and navigation: issues and probe log (bottom panel over the canvas), unconnected ports, statistics,
// propagation delay, global tunnels and the sub-circuit hierarchy (dialogs from the Tools menu).
import { ChartColumn, ListTree, ScrollText, Timer, TriangleAlert, Unplug, Waypoints } from 'lucide-react'
import type { EditorState } from '../../../core/types'
import { appMenuContributions, canvasOverlays, register } from '../registry'
import { BottomPanel } from './BottomPanel'
import { bottomPanel } from './store'
import './analysis.css'
import { t } from '../../../i18n/en/analysis'

/** Shows the issues panel, e.g. from the issue count in the status bar. */
export const showIssues = () => bottomPanel.show('issues')

const dialogs = () => import('./dialogs')

const circuitShown = (s: EditorState) => !!s.circuit && !s.document
const editing = (s: EditorState) => circuitShown(s) && s.mode === 'edit'

register(canvasOverlays, (o) => o.id, { id: 'analysis', component: BottomPanel })

register(appMenuContributions.simulate, (c) => c.id, {
	id: 'analysis',
	entries: (state) => [
		{ label: t('issues'), icon: <TriangleAlert size={15} />, disabled: !circuitShown(state), onSelect: () => bottomPanel.toggle('issues') },
		{ label: t('probeLog'), icon: <ScrollText size={15} />, disabled: !circuitShown(state), onSelect: () => bottomPanel.toggle('log') },
	],
})

register(appMenuContributions.tools, (c) => c.id, {
	id: 'analysis',
	entries: (state) => [
		{ label: t('findUnconnected'), icon: <Unplug size={15} />, disabled: !state.project || state.mode !== 'edit', onSelect: () => void dialogs().then((m) => m.showFindUnconnected()) },
		{ label: t('statistics'), icon: <ChartColumn size={15} />, disabled: !circuitShown(state), onSelect: () => void dialogs().then((m) => m.showStatistics()) },
		{ label: t('propagationDelay'), icon: <Timer size={15} />, disabled: !editing(state), onSelect: () => void dialogs().then((m) => m.showPropagationDelay()) },
	],
})

// Overviews of the project's structure
register(appMenuContributions.view, (c) => c.id, {
	id: 'analysis',
	entries: (state) => [
		{ label: t('hierarchy'), icon: <ListTree size={15} />, disabled: !circuitShown(state), onSelect: () => void import('./HierarchyDialog').then((m) => m.showHierarchy()) },
		{ label: t('globalTunnels'), icon: <Waypoints size={15} />, disabled: !state.project, onSelect: () => void import('./TunnelsDialog').then((m) => m.showGlobalTunnels()) },
	],
})
