// Keeping versions of circuits, without the history's menu entries and dialog (see index.tsx).
import { engine } from '../../../core/engine'
import type { Version } from '../../../core/history'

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
