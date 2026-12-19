// Typed access to the Kotlin `WebLibraries` API: the project tree (folders, moving items), project and library
// properties, and user libraries.
import { engine } from '../../../core/engine'
import type { ItemKind } from '../../../core/types'
import { useQuery } from '../../hooks'

const api = () => engine.api.libraryManager

/** Translations of a name or description by language code ("en", "de"). */
export type Translations = Record<string, string>

export interface TreeFolder {
	kind: 'folder'
	/** Dot-separated indexes from the root, e.g. "2.0" */
	path: string
	name: string
	children: TreeNode[]
}

export interface TreeItem {
	kind: ItemKind
	path: string
	uuid: string
	/** Palette key of circuits, for placing them as sub-circuits */
	key: string | null
	name: string
	type: string | null
	isDefault: boolean
	isOpen: boolean
}

export type TreeNode = TreeFolder | TreeItem

export interface Tree {
	kind: 'project' | 'library'
	uuid: string
	name: string
	children: TreeNode[]
}

export interface FolderInfo {
	name: Translations
	circuits: number
	items: number
	folders: number
}

export interface Preference {
	key: string
	label: string
	type: 'integer' | 'choice'
	value: string | number | null
	min: number | null
	max: number | null
	choices: { id: string; label: string }[] | null
}

export interface LibraryProperties {
	kind: 'project' | 'library'
	uuid: string
	name: Translations
	description: Translations
	preferences: Preference[]
	circuits: number
	items: number
	folders: number
	/** Names of all libraries the project or library uses */
	imports: string[]
}

export interface PropertiesUpdate {
	name: Translations
	description: Translations
	preferences: Record<string, string | number>
}

export interface UserLibrary {
	uuid: string
	name: string
	description: string
	isOpen: boolean
}

export interface LibraryImport {
	uuid: string
	name: string
	description: string
	system: boolean
	/** Imported directly by the open project or library */
	imported: boolean
	/** Available through another imported library */
	indirect: boolean
	/** Imports the open library, so it can't be imported by it */
	cyclic: boolean
	/** The standard library imported by new projects */
	isDefault: boolean
	/** Imported by the open project or library, but not in this browser */
	missing: boolean
	/** The file a missing library was last imported from or exported to, if known */
	file?: string | null
}

/**
 * An item of a stored library that a library file replacing it lacks (reason `missing`), or a circuit used as
 * sub-circuit whose pins differ in the file (`pins`).
 */
export interface MissingItem {
	name: string
	reason: 'missing' | 'pins'
	/** Projects and libraries whose circuits use it */
	usedIn: string[]
}

/** What this browser knows about a library, e.g. a missing one: its name and the file it was last seen in. */
export interface KnownLibrary {
	uuid: string
	name: string | null
	file: string | null
}

export type ImportStatus = 'ok' | 'exists' | 'nameExists' | 'staleReference' | 'open' | 'invalid'

const parse = <T,>(json: string, fallback: T): T => (json ? (JSON.parse(json) as T) : fallback)

/** The tree of the open project or library; null without one, `undefined` until loaded. */
export function useLibraryTree() {
	return useQuery<Tree | null>('libraryManager.tree')
}

/** The user's libraries, kept up to date; `undefined` until loaded. */
export function useUserLibraries() {
	return useQuery<UserLibrary[]>('libraryManager.list')
}

/** The libraries the open project or library can import, kept up to date; `undefined` until loaded. */
export function useLibraryImports() {
	return useQuery<LibraryImport[]>('libraryManager.imports')
}

export const libraryApi = {
	tree: async (): Promise<Tree | null> => parse(await api().tree(), null),
	/** Returns the path of the new folder, or '' if it couldn't be added. */
	addFolder: (parent: string, name: string): Promise<string> => api().addFolder(parent, name),
	folder: async (path: string): Promise<FolderInfo | null> => parse(await api().folder(path), null),
	renameFolder: (path: string, name: Translations) => api().renameFolder(path, JSON.stringify(name)),
	deleteFolder: (path: string) => api().deleteFolder(path),
	canMove: (source: string, target: string): Promise<boolean> => api().canMove(source, target),
	/** Returns false if [source] may not be moved into [target]. */
	move: (source: string, target: string, index: number): Promise<boolean> => api().move(source, target, index),
	moveItem: (uuid: string, target: string) => api().moveItem(uuid, target),
	/** Returns the UUID of the new circuit, or '' if it couldn't be created. */
	createCircuit: (name: string, type: 'digital' | 'analog', folder: string): Promise<string> => api().createCircuit(name, type, folder),

	properties: async (): Promise<LibraryProperties | null> => parse(await api().properties(), null),
	setProperties: (update: PropertiesUpdate) => api().setProperties(JSON.stringify(update)),

	list: async (): Promise<UserLibrary[]> => parse(await api().list(), []),
	/** Returns the UUID of the new library, or '' if it couldn't be created. */
	create: (name: string, description: string, importUuid: string): Promise<string> => api().create(name, description, importUuid),
	open: (uuid: string) => api().open(uuid),
	close: () => api().close(),
	rename: (uuid: string, name: string) => api().rename(uuid, name),
	usedBy: async (uuid: string): Promise<string[]> => parse(await api().usedBy(uuid), []),
	delete: (uuid: string) => api().delete(uuid),
	/**
	 * Exports library [uuid] as JSON, with the contents of its non-volatile parts if [withData] (for copies kept in the
	 * browser), remembering that it is saved as [fileName] if set.
	 */
	exportLibrary: (uuid: string, withData = false, fileName = ''): Promise<string> => api().exportLibrary(uuid, withData, fileName),
	importLibrary: async (json: string, replace: boolean): Promise<{ status: ImportStatus; uuid: string; name: string }> =>
		parse(await api().importLibrary(json, replace), { status: 'invalid' as ImportStatus, uuid: '', name: '' }),
	/** What replacing the stored library with exported library [json] would break (see [MissingItem]). */
	missingInImport: async (json: string): Promise<MissingItem[]> => parse(await api().missingInImport(json), []),

	imports: async (): Promise<LibraryImport[]> => parse(await api().imports(), []),
	known: async (uuids: string[]): Promise<KnownLibrary[]> => parse(await api().known(JSON.stringify(uuids)), []),
	addImport: (uuid: string) => api().addImport(uuid),
	removeImport: (uuid: string) => api().removeImport(uuid),
}
