// Earlier versions of circuits (desktop: "Show history"): kept in the browser when saving now and then and before
// changes that can't be undone, listed with a preview, and restored on request. See `core/history.ts`.
import { History } from 'lucide-react'
import { engine } from '../../../core/engine'
import { appMenuContributions, register } from '../registry'
import { circuitPath } from './api'
import { t } from '../../../i18n/en/history'

export { circuitPath, keepVersion, storeFolder, type Version } from './api'

const dialog = () => import('./HistoryDialog')

/** Lists the kept versions of circuit [uuid] to preview and restore one. */
export const showHistory = async (uuid: string, name: string) => (await dialog()).showHistory({ uuid, name })

/** Lists the circuits deleted from the open project that can be restored. */
export const showDeletedCircuits = async () => (await dialog()).showHistory(null)

register(appMenuContributions.edit, (c) => c.id, {
	id: 'history',
	last: true,
	entries: (state) => {
		const circuit = state.circuit
		return [
			{
				label: t('versionHistory'),
				icon: <History size={15} />,
				disabled: !circuit || !!state.document,
				onSelect: () => circuit && void showHistory(circuit.uuid, circuit.name),
			},
		]
	},
})

// Closing a circuit (opening another item or project) ends its undo history, so its last state is kept as a version
// if it changed since its last one
let openPath: string | null = null
engine.subscribe(() => {
	const { circuit, document } = engine.state
	const path = circuit && !document ? circuitPath(circuit.uuid) : null
	if (path === openPath) return
	if (openPath) void engine.call(['$host', 'circuitLeft'], openPath).catch(() => {})
	openPath = path
})
