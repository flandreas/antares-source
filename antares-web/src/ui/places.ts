// Where the user is: the open project or library and the open item. It is kept in the URL (`?p=<project>` or
// `?l=<library>`, plus `&c=<item>`), so that reloading, Back/Forward and bookmarks work, and in localStorage, so that
// a new visit continues there. Also remembers the order in which projects were opened.
import { engine } from '../core/engine'
import type { ProjectNode } from '../core/types'
import { libraryApi } from './features/library/api'

export interface Place {
	kind: 'project' | 'library'
	uuid: string
	/** The open circuit or document */
	item: string | null
}

const LAST_PLACE = 'antares.lastPlace'
const RECENT = 'antares.recentProjects'
/** Written by earlier versions: the UUID of the last project */
const LEGACY_LAST_PROJECT = 'antares.lastProject'
const MAX_RECENT = 100

function load<T>(key: string): T | null {
	try {
		const value = localStorage.getItem(key)
		return value === null ? null : (JSON.parse(value) as T)
	} catch {
		return null
	}
}

function store(key: string, value: unknown) {
	try {
		if (value === null) localStorage.removeItem(key)
		else localStorage.setItem(key, JSON.stringify(value))
	} catch {
		// Storage unavailable
	}
}

/** The place in the page's URL, if any. */
export function placeFromUrl(): Place | null {
	const params = new URLSearchParams(location.search)
	const project = params.get('p')
	const uuid = project ?? params.get('l')
	return uuid ? { kind: project ? 'project' : 'library', uuid, item: params.get('c') } : null
}

/** Where the user was at the end of the last visit. */
export function lastPlace(): Place | null {
	const place = load<Place>(LAST_PLACE)
	if (place?.uuid) return place
	try {
		const legacy = localStorage.getItem(LEGACY_LAST_PROJECT)
		return legacy ? { kind: 'project', uuid: legacy, item: null } : null
	} catch {
		return null
	}
}

function urlOf(place: Place | null): string {
	const params = new URLSearchParams(location.search)
	for (const key of ['p', 'l', 'c']) params.delete(key)
	if (place) {
		params.set(place.kind === 'project' ? 'p' : 'l', place.uuid)
		if (place.item) params.set('c', place.item)
	}
	const query = params.toString()
	return `${location.pathname}${query ? `?${query}` : ''}${location.hash}`
}

/**
 * Shows [place] in the URL and remembers it. Opening another project or library adds a history entry (so Back returns
 * to the previous one, or to the projects screen), unless [replace] is set; other changes update the current entry.
 */
export function showPlace(place: Place | null, replace = false) {
	if (place) {
		store(LAST_PLACE, place)
		if (place.kind === 'project') touchRecent(place.uuid)
	}
	const url = urlOf(place)
	if (url === `${location.pathname}${location.search}${location.hash}`) return
	const current = placeFromUrl()
	if (!replace && place && current?.uuid !== place.uuid) history.pushState(null, '', url)
	else history.replaceState(null, '', url)
}

/** UUIDs of projects, most recently opened first. */
export function recentProjects(): string[] {
	const recent = load<string[]>(RECENT)
	return Array.isArray(recent) ? recent : []
}

function touchRecent(uuid: string) {
	const recent = recentProjects()
	if (recent[0] !== uuid) store(RECENT, [uuid, ...recent.filter((u) => u !== uuid)].slice(0, MAX_RECENT))
}

/** Sorts [projects] by when they were last opened, most recent first; projects never opened follow by name. */
export function byRecency<T extends { uuid: string; name: string }>(projects: T[]): T[] {
	const order = new Map(recentProjects().map((uuid, i) => [uuid, i]))
	return [...projects].sort(
		(a, b) => (order.get(a.uuid) ?? Infinity) - (order.get(b.uuid) ?? Infinity) || a.name.localeCompare(b.name),
	)
}

/** The open project or library and item. */
export function currentPlace(): Place | null {
	const { project, document, circuit } = engine.state
	return project ? { kind: project.kind, uuid: project.uuid, item: document?.uuid ?? circuit?.uuid ?? null } : null
}

/** Whether [nodes] (e.g. the open project's items) contain item [uuid]. */
export function containsItem(nodes: ProjectNode[] | null, uuid: string): boolean {
	return !!nodes?.some((n) => (n.kind === 'folder' ? containsItem(n.children, uuid) : n.uuid === uuid))
}

/** The default circuit of a project, or its first circuit. */
function defaultCircuit(nodes: ProjectNode[] | null): string | null {
	const circuits: string[] = []
	let found: string | null = null
	const walk = (list: ProjectNode[] | null) =>
		list?.forEach((n) => {
			if (n.kind === 'folder') walk(n.children)
			else if (n.kind === 'circuit') {
				circuits.push(n.uuid)
				if (n.isDefault) found ??= n.uuid
			}
		})
	walk(nodes)
	return found ?? circuits[0] ?? null
}

/** What [goTo] found: the place, its project or library but not the item, or neither. */
export type GoToResult = 'ok' | 'noItem' | 'missing'

/** Opens [place] if it still exists. */
export async function goTo(place: Place): Promise<GoToResult> {
	if (engine.state.project?.uuid !== place.uuid) {
		if (place.kind === 'project') {
			if (!engine.projects.some((p) => p.uuid === place.uuid)) return 'missing'
			// Opens the item right away if it is a circuit, else none
			await engine.openProject(place.uuid, place.item ?? '')
		} else {
			if (!(await libraryApi.list()).some((l) => l.uuid === place.uuid)) return 'missing'
			await libraryApi.open(place.uuid)
		}
	}
	if (engine.state.project?.uuid !== place.uuid) return 'missing'
	const item = place.item && containsItem(engine.items, place.item) ? place.item : null
	const open = currentPlace()?.item ?? null
	const target = item ?? (open ? null : defaultCircuit(engine.items))
	if (target && target !== open) await engine.api.openItem(target)
	return place.item && !item ? 'noItem' : 'ok'
}
