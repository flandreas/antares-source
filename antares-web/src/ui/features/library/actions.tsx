// User-facing operations on the project tree and on user libraries, with their dialogs.
import { engine } from '../../../core/engine'
import { dialogs } from '../../Dialogs'
import { download, fileNameOf, itemNames, offerUndo } from '../../projectActions'
import { libraryApi, type Translations, type TreeNode } from './api'
import { FolderPropertiesDialog } from './FolderPropertiesDialog'
import { recentProjects } from '../../places'

function uniqueName(base: string, existing: string[]): string {
	if (!existing.includes(base)) return base
	let i = 2
	while (existing.includes(`${base} ${i}`)) i++
	return `${base} ${i}`
}

const folderNames = (nodes: TreeNode[] | undefined) =>
	(nodes ?? []).filter((n) => n.kind === 'folder').map((n) => n.name)

/** Children of folder [path] ("" for the root). */
async function childrenOf(path: string): Promise<TreeNode[] | undefined> {
	let nodes = (await libraryApi.tree())?.children
	if (path === '') return nodes
	for (const index of path.split('.')) {
		const node = nodes?.[Number(index)]
		nodes = node?.kind === 'folder' ? node.children : undefined
	}
	return nodes
}

/** Asks for a name and adds a folder to folder [parent] (desktop: `AddLibraryFolderAction`). */
export async function newFolder(parent: string): Promise<void> {
	const names = folderNames(await childrenOf(parent))
	const name = await dialogs.prompt({
		title: 'New folder',
		label: 'Folder name',
		initial: uniqueName('New folder', names),
		confirmLabel: 'Create folder',
		validate: (v) => (names.includes(v) ? 'A folder with this name already exists here.' : null),
	})
	if (name) await libraryApi.addFolder(parent, name)
}

/** Renames folder [path] in the current language, keeping other translations. */
export async function renameFolder(path: string, current: string): Promise<void> {
	const parent = path.includes('.') ? path.slice(0, path.lastIndexOf('.')) : ''
	const names = folderNames(await childrenOf(parent)).filter((n) => n !== current)
	const name = await dialogs.prompt({
		title: 'Rename folder',
		label: 'Folder name',
		initial: current,
		confirmLabel: 'Rename',
		validate: (v) => (names.includes(v) ? 'A folder with this name already exists here.' : null),
	})
	if (!name || name === current) return
	const info = await libraryApi.folder(path)
	await libraryApi.renameFolder(path, { ...(info?.name ?? {}), en: name })
}

/** Shows the properties of folder [path] (desktop: `LibraryFolderPropertiesAction`). */
export async function folderProperties(path: string, editable: boolean): Promise<void> {
	const info = await libraryApi.folder(path)
	if (!info) return
	const name = await dialogs.custom<Translations>((done) => <FolderPropertiesDialog info={info} editable={editable} done={done} />)
	if (name) await libraryApi.renameFolder(path, name)
}

export async function deleteFolder(path: string, name: string): Promise<void> {
	const ok = await dialogs.confirm({
		title: 'Delete folder',
		message: (
			<>
				Delete the folder <strong>{name}</strong>?
			</>
		),
		confirmLabel: 'Delete',
		danger: true,
	})
	if (ok) await libraryApi.deleteFolder(path)
}

/** Asks for a name and creates a circuit in folder [folder]. */
export async function newCircuitIn(folder: string, type: 'digital' | 'analog'): Promise<void> {
	const names = itemNames('circuit')
	const name = await dialogs.prompt({
		title: type === 'analog' ? 'New analog circuit' : 'New circuit',
		label: 'Circuit name',
		initial: uniqueName(type === 'analog' ? 'Analog circuit' : 'Circuit', names),
		confirmLabel: 'Create circuit',
		validate: (v) => (names.includes(v) ? 'A circuit with this name already exists.' : null),
	})
	if (name) await libraryApi.createCircuit(name, type, folder)
}

const itemUuids = (nodes: TreeNode[] | undefined, into = new Set<string>()): Set<string> => {
	nodes?.forEach((n) => (n.kind === 'folder' ? itemUuids(n.children, into) : into.add(n.uuid)))
	return into
}

/**
 * Runs a "New …" action of the project panel (which adds the item at the top level) and moves the created item
 * into folder [folder].
 */
export async function newItemIn(folder: string, run: () => void | Promise<void>): Promise<void> {
	const before = itemUuids((await libraryApi.tree())?.children)
	await run()
	if (folder === '') return
	// Engine calls run in order, so this sees the item created by [run]
	for (const uuid of itemUuids((await libraryApi.tree())?.children)) {
		if (!before.has(uuid)) void libraryApi.moveItem(uuid, folder)
	}
}

/** ---- User libraries */

/** Opens user library [uuid] for editing, replacing the open project. */
export function openLibrary(uuid: string): Promise<void> {
	return libraryApi.open(uuid)
}

/** Closes the open library and reopens the most recent project, if any. */
export async function closeLibrary(): Promise<void> {
	await libraryApi.close()
	const last = recentProjects().find((uuid) => engine.projects.some((p) => p.uuid === uuid))
	if (last) await engine.openProject(last)
}

export async function renameLibrary(uuid: string, current: string): Promise<void> {
	const names = (await libraryApi.list()).filter((l) => l.uuid !== uuid).map((l) => l.name)
	const name = await dialogs.prompt({
		title: 'Rename library',
		label: 'Library name',
		initial: current,
		confirmLabel: 'Rename',
		validate: (v) => (names.includes(v) ? 'A library with this name already exists.' : null),
	})
	if (name && name !== current) await libraryApi.rename(uuid, name)
}

export async function deleteLibrary(uuid: string, name: string): Promise<boolean> {
	const users = await libraryApi.usedBy(uuid)
	const ok = await dialogs.confirm({
		title: 'Delete library',
		message: (
			<>
				<p className="dialog-p">
					Delete the library <strong>{name}</strong> and all its circuits from this browser?
				</p>
				{users.length > 0 && (
					<p className="dialog-p library-warning">
						Used by {users.join(', ')}. Circuits there that use components of this library will no longer work.
					</p>
				)}
			</>
		),
		confirmLabel: 'Delete library',
		danger: true,
	})
	if (!ok) return false
	const backup = await libraryApi.exportLibrary(uuid)
	await libraryApi.delete(uuid)
	await engine.call(['$host', 'removeFiles'], `user/${uuid}/`)
	if (backup) offerUndo(`Deleted “${name}”`, async () => void (await libraryApi.importLibrary(backup, false)))
	return true
}

export async function exportLibrary(uuid: string, name: string): Promise<void> {
	const json = await libraryApi.exportLibrary(uuid)
	if (!json) return
	const fileName = `${fileNameOf(name, 'library')}.acl`
	const { libraryToAcl } = await import('./libraryFile')
	download(fileName, await libraryToAcl(json), 'application/zip')
	engine.message('success', '', `Exported ${fileName}`)
}

/** Lets the user pick a `.acl` library file and imports it (desktop: `LibraryImportProcess`). */
export function importLibrary(): Promise<void> {
	return new Promise((resolve) => {
		const input = document.createElement('input')
		input.type = 'file'
		input.accept = '.acl'
		input.onchange = async () => {
			const file = input.files?.[0]
			if (!file) return resolve()
			let parsed: { json: string; name: string }
			try {
				const { aclToLibrary } = await import('./libraryFile')
				parsed = await aclToLibrary(new Uint8Array(await file.arrayBuffer()))
			} catch (e) {
				const { ImportError } = await import('../../../core/projectFile')
				const text = e instanceof ImportError ? e.message : 'The file is not an Antares library (.acl).'
				engine.message('error', 'Import failed', text)
				return resolve()
			}
			let result = await libraryApi.importLibrary(parsed.json, false)
			if (result.status === 'exists') {
				const replace = await dialogs.confirm({
					title: 'Replace library?',
					message: (
						<>
							The library <strong>{result.name}</strong> already exists in this browser. Importing replaces it with
							the version from the file.
						</>
					),
					confirmLabel: 'Replace',
					danger: true,
				})
				if (!replace) return resolve()
				result = await libraryApi.importLibrary(parsed.json, true)
			}
			const messages: Record<typeof result.status, [string, string]> = {
				ok: ['success', `Imported “${result.name}”`],
				exists: ['error', ''],
				open: ['error', `“${result.name}” is open. Close it before replacing it.`],
				nameExists: ['error', `A different library named “${result.name}” already exists. Rename it first.`],
				staleReference: ['error', `“${result.name}” uses a library that doesn't exist in this browser. Import that library first.`],
				invalid: ['error', 'The file is not a valid Antares library.'],
			}
			const [type, text] = messages[result.status]
			if (text) engine.message(type as 'success' | 'error', result.status === 'ok' ? '' : 'Import failed', text)
			resolve()
		}
		input.click()
	})
}
