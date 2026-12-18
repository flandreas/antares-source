// Earlier versions of circuits (desktop: "Show history"): kept in the browser when saving now and then and before
// changes that can't be undone, listed with a preview, and restored on request. See `core/history.ts`.
import { History } from 'lucide-react'
import { engine } from '../../../core/engine'
import type { Version } from '../../../core/history'
import { appMenuContributions, register } from '../registry'
import { t } from '../../../i18n/en/history'

export type { Version }

/** The folder of the open project's or library's stored files, e.g. "projects/<uuid>/". */
export function storeFolder(): string | null {
	const project = engine.state.project
	return project ? `${project.kind === 'library' ? 'user' : 'projects'}/${project.uuid}/` : null
}

/** The path of the stored file of circuit [uuid] in the open project or library. */
export function circuitPath(uuid: string): string | null {
	const folder = storeFolder()
	return folder && `${folder}${uuid}.cir`
}

/**
 * Keeps the current version of circuit [uuid] (by default the open one) before a change that can't be undone, e.g.
 * extracting a sub-circuit. Returns the version's id, or null if there is nothing to keep. Never fails.
 */
export async function keepVersion(reason: string, uuid = engine.state.circuit?.uuid, name?: string): Promise<number | null> {
	const path = uuid ? circuitPath(uuid) : null
	if (!path) return null
	return engine.call<number | null>(['$host', 'keepVersion'], path, reason, name).catch(() => null)
}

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
