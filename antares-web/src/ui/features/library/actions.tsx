// User-facing operations on the project tree and on user libraries, with their dialogs.
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { download, fileNameOf, itemNames, keepCircuitVersions, offerUndo, pickFiles, UNDO_TIME } from '../../projectActions'
import { libraryApi, type MissingItem, type Translations, type TreeNode } from './api'
import { recentProjects } from '../../places'
import { language } from '../../../i18n'
import { t } from '../../../i18n/en/library'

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
		title: t('newFolder'),
		label: t('folderName'),
		initial: uniqueName(t('newFolder'), names),
		confirmLabel: t('createFolder'),
		validate: (v) => (names.includes(v) ? t('folderExists') : null),
	})
	if (name) await libraryApi.addFolder(parent, name)
}

/** Renames folder [path] in the current language, keeping other translations. */
export async function renameFolder(path: string, current: string): Promise<void> {
	const parent = path.includes('.') ? path.slice(0, path.lastIndexOf('.')) : ''
	const names = folderNames(await childrenOf(parent)).filter((n) => n !== current)
	const name = await dialogs.prompt({
		title: t('renameFolder'),
		label: t('folderName'),
		initial: current,
		confirmLabel: t('rename'),
		validate: (v) => (names.includes(v) ? t('folderExists') : null),
	})
	if (!name || name === current) return
	const info = await libraryApi.folder(path)
	await libraryApi.renameFolder(path, { ...(info?.name ?? {}), [language]: name })
}

/** Shows the properties of folder [path] (desktop: `LibraryFolderPropertiesAction`). */
export async function folderProperties(path: string, editable: boolean): Promise<void> {
	const info = await libraryApi.folder(path)
	if (!info) return
	const { FolderPropertiesDialog } = await import('./FolderPropertiesDialog')
	const name = await dialogs.custom<Translations>((done) => <FolderPropertiesDialog info={info} editable={editable} done={done} />)
	if (name) await libraryApi.renameFolder(path, name)
}

export async function deleteFolder(path: string, name: string): Promise<void> {
	const ok = await dialogs.confirm({
		title: t('deleteFolder'),
		message: (
			<>
				{t('deleteFolderBefore')}
				<strong>{name}</strong>
				{t('deleteFolderAfter')}
			</>
		),
		confirmLabel: t('delete'),
		danger: true,
	})
	if (ok) await libraryApi.deleteFolder(path)
}

/** Asks for a name and creates a circuit in folder [folder]. */
export async function newCircuitIn(folder: string, type: 'digital' | 'analog'): Promise<void> {
	const names = itemNames('circuit')
	const name = await dialogs.prompt({
		title: type === 'analog' ? t('newAnalogCircuit') : t('newCircuit'),
		label: t('circuitName'),
		initial: uniqueName(type === 'analog' ? t('analogCircuit') : t('circuit'), names),
		confirmLabel: t('createCircuit'),
		validate: (v) => (names.includes(v) ? t('circuitExists') : null),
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
		title: t('renameLibrary'),
		label: t('libraryName'),
		initial: current,
		confirmLabel: t('rename'),
		validate: (v) => (names.includes(v) ? t('libraryExists') : null),
	})
	if (name && name !== current) await libraryApi.rename(uuid, name)
}

export async function deleteLibrary(uuid: string, name: string): Promise<boolean> {
	const users = await libraryApi.usedBy(uuid)
	const ok = await dialogs.confirm({
		title: t('deleteLibrary'),
		message: (
			<>
				<p className="dialog-p">
					{t('deleteLibraryBefore')}
					<strong>{name}</strong>
					{t('deleteLibraryAfter')}
				</p>
				{users.length > 0 && <p className="dialog-p library-warning">{t('usedBy', users.join(', '))}</p>}
			</>
		),
		confirmLabel: t('deleteLibrary'),
		danger: true,
	})
	if (!ok) return false
	// With the contents of non-volatile parts, which undoing brings back too
	const backup = await libraryApi.exportLibrary(uuid, true)
	await libraryApi.delete(uuid)
	// Its versions are kept until the deletion can't be undone any more
	await engine.call(['$host', 'removeFiles'], `user/${uuid}/`, 2 * UNDO_TIME)
	if (backup) {
		offerUndo(t('deleted', name), async () => {
			// Never replaces a library imported again in the meantime
			const { status } = await libraryApi.importLibrary(backup, false)
			if (status !== 'ok') engine.message('info', '', t('cantRestore', name))
		})
	}
	return true
}

export async function exportLibrary(uuid: string, name: string): Promise<void> {
	const fileName = `${fileNameOf(name, 'library')}.acl`
	const json = await libraryApi.exportLibrary(uuid, false, fileName)
	if (!json) return
	const { libraryToAcl } = await import('./libraryFile')
	download(fileName, await libraryToAcl(json), 'application/zip')
	engine.message('success', '', t('exported', fileName))
}

/** Lets the user pick `.acl` library files and imports them (desktop: `LibraryImportProcess`). */
export function importLibrary(): Promise<void> {
	return pickFiles('.acl')
}

/**
 * Asks whether to replace the library [name] by the one from a file, or to import it as a copy, listing the [missing]
 * items the file lacks. Resolves to null if the user cancels.
 */
function chooseLibraryImport(name: string, missing: MissingItem[]): Promise<'replace' | 'copy' | null> {
	return dialogs.custom<'replace' | 'copy'>((done) => (
		<DialogFrame title={t('replaceLibrary')} onCancel={() => done(null)}>
			<div className="dialog-body">
				<p className="dialog-p">
					{t('libraryExistsBefore')}
					<strong>{name}</strong>
					{t('libraryExistsAfter')}
				</p>
				<ItemList items={missing.filter((i) => i.reason === 'missing')} heading={(n) => t('missingInFile', n)} />
				<ItemList items={missing.filter((i) => i.reason === 'pins')} heading={(n) => t('pinsChangedInFile', n)} />
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn" onClick={() => done(null)}>
					{t('cancel')}
				</button>
				{/* Not in the accent colour, which is close to the danger colour: only replacing is destructive */}
				<button type="button" className="btn" autoFocus onClick={() => done('copy')}>
					{t('importAsCopy')}
				</button>
				<button type="button" className="btn btn-danger" onClick={() => done('replace')}>
					{t('replace')}
				</button>
			</div>
		</DialogFrame>
	))
}

/** A warning about [items] that replacing a library breaks, with the projects and libraries that use them. */
function ItemList({ items, heading }: { items: MissingItem[]; heading: (count: number) => string }) {
	if (items.length === 0) return null
	return (
		<div className="dialog-p library-warning">
			{heading(items.length)}
			<ul className="library-missing">
				{items.map((item, i) => (
					<li key={i}>
						<strong>{item.name}</strong>
						{item.usedIn.length > 0 && t('usedIn', item.usedIn.join(', '))}
					</li>
				))}
			</ul>
		</div>
	)
}

/** Exported library [json] to be imported under [name], as a new library if [copy]. */
const renamed = (json: string, name: string, copy: boolean) => JSON.stringify({ ...(JSON.parse(json) as object), rename: name, ...(copy ? { copy } : {}) })

/**
 * Imports the exported library [data] from file [fileName], asking whether to replace it or import it as a copy if it
 * is there already, and to rename it if another library has its name. Replacing can be undone for a while, and keeps
 * the replaced circuits as versions. Reports success if [single]. Resolves whether it was imported.
 */
export async function importLibraryFile(data: Uint8Array, fileName: string, single: boolean): Promise<boolean> {
	let parsed: { json: string; name: string }
	try {
		const { aclToLibrary } = await import('./libraryFile')
		parsed = await aclToLibrary(data)
	} catch (e) {
		const { ImportError } = await import('../../../core/projectFile')
		const text = e instanceof ImportError ? e.message : t('notAcl')
		engine.message('error', t('importFailedOf', fileName), text)
		return false
	}
	// The file's name is remembered, to name the library if it goes missing
	let json = JSON.stringify({ ...(JSON.parse(parsed.json) as object), fileName })
	let result = await libraryApi.importLibrary(json, false)
	const names = async () => (await libraryApi.list()).map((l) => l.name)
	let backup = ''
	if (result.status === 'exists') {
		const choice = await chooseLibraryImport(result.name, await libraryApi.missingInImport(json))
		if (!choice) return false
		if (choice === 'copy') {
			json = renamed(json, uniqueName(result.name, await names()), true)
		} else {
			backup = await libraryApi.exportLibrary(result.uuid, true)
			if (backup) await keepCircuitVersions(backup, t('beforeReplacing'), 'user')
		}
		result = await libraryApi.importLibrary(json, choice === 'replace')
	}
	if (result.status === 'nameExists') {
		// Another library has this name: the user's own one stays as it is
		const name = uniqueName(result.name, await names())
		const ok = await dialogs.confirm({
			title: t('nameTakenTitle'),
			message: (
				<>
					{t('nameTakenBefore')}
					<strong>{result.name}</strong>
					{t('nameTakenAfter')}
					<strong>{name}</strong>?
				</>
			),
			confirmLabel: t('importAsName', name),
		})
		if (!ok) return false
		json = renamed(json, name, false)
		result = await libraryApi.importLibrary(json, !!backup)
	}
	const messages: Record<typeof result.status, string> = {
		ok: t('imported', result.name),
		exists: '',
		open: t('importOpen', result.name),
		nameExists: t('importNameExists', result.name),
		staleReference: t('importStaleReference', result.name),
		invalid: t('importInvalid'),
	}
	if (result.status !== 'ok') engine.message('error', t('importFailedOf', fileName), messages[result.status])
	else if (backup) {
		const name = result.name
		offerUndo(t('replacedLibrary', name), async () => {
			const { status } = await libraryApi.importLibrary(backup, true)
			if (status !== 'ok') engine.message('info', '', status === 'open' ? t('importOpen', name) : t('cantRestore', name))
		})
	} else if (single) engine.message('success', '', messages.ok)
	return result.status === 'ok'
}
