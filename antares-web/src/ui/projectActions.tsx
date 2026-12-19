// User-facing project and circuit operations with their dialogs.
import { engine } from '../core/engine'
import { DialogFrame, dialogs } from './Dialogs'
import type { ItemKind, ProjectItem, ProjectNode } from '../core/types'
import { showToast } from './Toasts'
import { keepVersion } from './features/history/api'
import { libraryApi } from './features/library/api'
import { containsItem } from './places'
import { editorReady } from './editorLoader'
import { language } from '../i18n'
import { t } from '../i18n/en/projects'

/** The zip and project file code, loaded when needed. */
const projectFile = () => import('../core/projectFile')

/** How long deleted projects, libraries and circuits can be restored with "Undo". */
export const UNDO_TIME = 10_000

/** Offers to undo a deletion for a while; [restore] brings the data back. */
export function offerUndo(text: string, restore: () => Promise<void>) {
	showToast({ type: 'info', text, duration: UNDO_TIME, action: { label: t('undo'), onClick: () => void restore() } })
}

/** [name] without the characters that file systems don't allow in file names. */
export function fileNameOf(name: string, fallback: string): string {
	const safe = name.replace(/[/\\:*?"<>|\u0000-\u001f]+/g, ' ').replace(/\s+/g, ' ').trim().replace(/^\.+/, '')
	// Names that Windows reserves for devices, also with an extension
	return /^(con|prn|aux|nul|com\d|lpt\d)$/i.test(safe) ? `${safe}_` : safe || fallback
}

export function uniqueName(base: string, existing: string[]): string {
	if (!existing.includes(base)) return base
	let i = 2
	while (existing.includes(`${base} ${i}`)) i++
	return `${base} ${i}`
}

export async function newProject(): Promise<void> {
	const names = engine.projects.map((p) => p.name)
	const name = await dialogs.prompt({
		title: t('newProject'),
		label: t('projectName'),
		initial: uniqueName(t('defaultProjectName'), names),
		confirmLabel: t('createProject'),
		validate: (v) => (names.includes(v) ? t('projectExists') : null),
	})
	if (!name) return
	await engine.createProject(name)
}

export async function renameProject(target?: { uuid: string; name: string }): Promise<void> {
	const project = target ?? engine.state.project
	if (!project) return
	const names = engine.projects.filter((p) => p.uuid !== project.uuid).map((p) => p.name)
	const name = await dialogs.prompt({
		title: t('renameProject'),
		label: t('projectName'),
		initial: project.name,
		confirmLabel: t('renameButton'),
		validate: (v) => (names.includes(v) ? t('projectExists') : null),
	})
	if (name && name !== project.name) engine.renameProject(project.uuid, name)
}

/** Copies project [uuid] under a new name and opens the copy, e.g. to experiment with a sample. */
export async function duplicateProject(uuid: string, currentName: string): Promise<void> {
	const names = engine.projects.map((p) => p.name)
	const name = await dialogs.prompt({
		title: t('duplicateProject'),
		label: t('copyName'),
		initial: uniqueName(t('copyOf', currentName), names),
		confirmLabel: t('duplicateButton'),
		validate: (v) => (names.includes(v) ? t('projectExists') : null),
	})
	if (!name) return
	const copy = await engine.duplicateProject(uuid, name)
	if (copy) await engine.openProject(copy)
}

export async function deleteProject(uuid: string, name: string): Promise<boolean> {
	const ok = await dialogs.confirm({
		title: t('deleteProject'),
		message: (
			<>
				{t('deleteProjectBefore')}
				<strong>{name}</strong>
				{t('deleteProjectAfter')}
			</>
		),
		confirmLabel: t('deleteProject'),
		danger: true,
	})
	if (!ok) return false
	const wasOpen = engine.state.project?.uuid === uuid
	// With the contents of non-volatile parts, which undoing brings back too
	const backup = await engine.exportProject(uuid, true)
	await engine.deleteProject(uuid)
	// Its versions are kept until the deletion can't be undone any more
	await engine.call(['$host', 'removeFiles'], `projects/${uuid}/`, 2 * UNDO_TIME)
	if (backup) {
		offerUndo(t('deleted', name), async () => {
			// A project with this UUID may be there again (e.g. the example opened anew): it is kept, the deleted one
			// comes back as a copy
			const again = engine.projects.some((p) => p.uuid === uuid)
			const { uuid: restored, error } = await engine.importProject(again ? asCopy(backup) : backup)
			if (!restored) return engine.message('error', t('importFailed'), error ?? t('notImported'))
			if (again) engine.message('info', '', t('restoredAsCopy', name))
			if (wasOpen) await engine.openProject(restored)
		})
	}
	return true
}

/** Exported project [json] with a new UUID and, if its name is taken, a new name. */
function asCopy(json: string): string {
	const project = JSON.parse(json) as ImportedProject
	const name = uniqueName(project.name, engine.projects.map((p) => p.name))
	return JSON.stringify({ ...project, uuid: crypto.randomUUID(), ...(name !== project.name ? { rename: name } : {}) })
}

/** Lets the browser download [content] as file. */
export function download(filename: string, content: BlobPart, type: string) {
	const url = URL.createObjectURL(new Blob([content], { type }))
	const a = document.createElement('a')
	a.href = url
	a.download = filename
	a.click()
	window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

/** Downloads [target] (by default the open project) as .acp file, without opening it. */
export async function exportProject(target?: { uuid: string; name: string }) {
	const project = target ?? engine.state.project
	if (!project) return
	const json = await engine.exportProject(project.uuid)
	if (!json) return
	const fileName = `${fileNameOf(project.name, 'project')}.acp`
	const { projectToAcp } = await projectFile()
	download(fileName, await projectToAcp(json), 'application/zip')
	engine.message('success', '', t('exported', fileName))
}

/** Downloads all projects and user libraries as one zip archive of `.acp` and `libraries/*.acl` files, as backup. */
export async function exportAllProjects() {
	const [{ projectToAcp }, { libraryToAcl }, { zipAsync }] = await Promise.all([
		projectFile(),
		import('./features/library/libraryFile'),
		import('../core/zip'),
	])
	const files: Record<string, Uint8Array> = {}
	const add = (base: string, extension: string, data: Uint8Array) => {
		let fileName = `${base}${extension}`
		for (let i = 2; fileName in files; i++) fileName = `${base} ${i}${extension}`
		files[fileName] = data
	}
	let projects = 0
	for (const project of engine.projects) {
		const json = await engine.exportProject(project.uuid)
		if (!json) continue
		// .acp and .acl files are compressed already
		add(fileNameOf(project.name, 'project'), '.acp', await projectToAcp(json))
		projects++
	}
	let libraries = 0
	for (const library of await libraryApi.list()) {
		const json = await libraryApi.exportLibrary(library.uuid, false, `${fileNameOf(library.name, 'library')}.acl`)
		if (!json) continue
		add(`libraries/${fileNameOf(library.name, 'library')}`, '.acl', await libraryToAcl(json))
		libraries++
	}
	// The local date, as YYYY-MM-DD
	const now = new Date()
	const date = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
	download(t('allProjectsFile', date), await zipAsync(files, 0), 'application/zip')
	engine.message('success', '', t('exportedAll', projects, libraries))
}

/** Lets the user pick exported projects (or a backup of them, see [exportAllProjects]) and imports them. */
export function importProject(): Promise<void> {
	return pickFiles('.acp,.zip')
}

/** Lets the user pick files with one of the [extensions] and imports them with [importFiles]. */
export function pickFiles(extensions: string): Promise<void> {
	return new Promise((resolve) => {
		const input = document.createElement('input')
		input.type = 'file'
		input.accept = extensions
		input.multiple = true
		input.onchange = () => void importFiles([...(input.files ?? [])]).finally(resolve)
		input.click()
	})
}

/**
 * Imports project (.acp), library (.acl) and backup (.zip, see [exportAllProjects]) files: libraries first, as
 * projects may use them. Opens the project if that is the only file.
 */
export async function importFiles(files: File[]): Promise<void> {
	if (files.length === 0) return
	// Imported projects are opened in the editor
	await editorReady()
	let entries: Array<{ name: string; data: () => Promise<Uint8Array> }> = files.map((f) => ({
		name: f.name,
		data: async () => new Uint8Array(await f.arrayBuffer()),
	}))
	const archives = entries.filter((e) => /\.zip$/i.test(e.name))
	for (const archive of archives) {
		try {
			const { unzipBounded } = await projectFile()
			const content = await unzipBounded(await archive.data(), 'project')
			entries.push(
				...Object.entries(content)
					.filter(([name]) => /\.(acp|acl)$/i.test(name))
					.map(([name, data]) => ({ name: name.slice(name.lastIndexOf('/') + 1), data: () => Promise.resolve(data) })),
			)
		} catch (e) {
			engine.message('error', t('importFailedOf', archive.name), await errorTextOf(e, t('notBackup')).catch(() => t('notBackup')))
		}
	}
	entries = entries.filter((e) => !archives.includes(e))
	const libraries = entries.filter((e) => /\.acl$/i.test(e.name))
	const projects = entries.filter((e) => !libraries.includes(e))
	const single = entries.length === 1 && archives.length === 0
	let imported = 0
	for (const library of libraries) {
		const { importLibraryFile } = await import('./features/library/actions')
		if (await importLibraryFile(await library.data(), library.name, single)) imported++
	}
	for (const project of projects) {
		if (await importProjectFile(await project.data(), project.name, single)) imported++
	}
	if (!single && imported > 0) engine.message('success', '', t('importedFiles', imported))
}

/** The message of import error [e], or [fallback] for errors that aren't about the file. */
async function errorTextOf(e: unknown, fallback: string): Promise<string> {
	const { ImportError } = await projectFile()
	return e instanceof ImportError ? e.message : fallback
}

/**
 * Imports the exported project [data] from file [fileName], asking what to do if it is there already. If [single],
 * opens it and reports success. Resolves whether it was imported.
 */
async function importProjectFile(data: Uint8Array, fileName: string, single: boolean): Promise<boolean> {
	let parsed: { json: string; name: string }
	try {
		const { acpToProject } = await projectFile()
		parsed = await acpToProject(data)
	} catch (e) {
		engine.message('error', t('importFailedOf', fileName), await errorTextOf(e, t('notAcp')).catch(() => t('notAcp')))
		return false
	}
	const project = await chooseImport(JSON.parse(parsed.json) as ImportedProject)
	if (!project) return false
	const replaced = engine.projects.find((p) => p.uuid === project.uuid)
	const wasOpen = engine.state.project?.uuid === project.uuid
	// Replacing keeps the replaced version: as circuit versions for good, and with Undo for a while
	const backup = replaced ? await engine.exportProject(project.uuid, true) : ''
	if (backup) await keepCircuitVersions(backup, t('beforeReplacing'))
	const { uuid, error } = await engine.importProject(JSON.stringify(project))
	if (!uuid) {
		engine.message('error', t('importFailedOf', fileName), error ?? t('notImported'))
		return false
	}
	if (single || wasOpen) await engine.openProject(uuid)
	const name = project.rename ?? parsed.name
	if (backup && replaced) {
		const current = await engine.exportProject(uuid)
		offerUndo(t('replacedProject', replaced.name), async () => {
			if ((await engine.exportProject(uuid)) !== current) return engine.message('info', '', t('cantUndoReplace', replaced.name))
			// Importing closes the project if it is open
			const open = engine.state.project?.uuid === uuid
			await engine.importProject(backup)
			if (open) await engine.openProject(uuid)
		})
	} else if (!(await warnOfMissingLibraries(parsed.json, name)) && single) {
		engine.message('success', '', t('importedProject', name))
	}
	return true
}

/**
 * Tells the user if the imported project [json] (named [name]) uses libraries that aren't in this browser, e.g.
 * because a teacher shared the project without its library: their parts are missing until they are imported too.
 * Resolves whether it did.
 */
async function warnOfMissingLibraries(json: string, name: string): Promise<boolean> {
	const { files } = JSON.parse(json) as { files: Record<string, string> }
	// Several (`imports`) or, in older files, one (`import`)
	const imports = /<project\b[^>]*\simports?=(['"])([^'"]*)\1/.exec(files['library.xml'] ?? '')?.[2].split(',').filter(Boolean) ?? []
	if (imports.length === 0) return false
	const present = new Set((await libraryApi.imports()).filter((l) => !l.missing).map((l) => l.uuid))
	if (engine.state.project) present.add(engine.state.project.uuid)
	const missing = imports.filter((uuid) => !present.has(uuid))
	if (missing.length === 0) return false
	// Named if the project file says which libraries they are (projects exported by the web editor do)
	const known = await libraryApi.known(missing)
	const names = known.flatMap((l) => (l.name ? [t('libraryLabel', l.name, l.file)] : []))
	showToast({
		type: 'warning',
		title: t('importedProject', name),
		text: names.length === missing.length ? t('missingNamedLibraries', names.join(', '), missing.length) : t('missingLibraries', missing.length),
		duration: 30_000,
		action: { label: t('importLibraryShort'), onClick: () => void pickFiles('.acl') },
	})
	return true
}

/**
 * Keeps the circuits of the exported project (or user library, with [root] "user") [json] as versions (see Edit ›
 * Version history), with their names.
 */
export async function keepCircuitVersions(json: string, reason: string, root: 'projects' | 'user' = 'projects') {
	const { uuid, files } = JSON.parse(json) as { uuid: string; files: Record<string, string> }
	const names = new Map<string, string>()
	const xml = new DOMParser().parseFromString(files['library.xml'] ?? '', 'application/xml')
	for (const element of xml.querySelectorAll('containerLibraryElement[uuid]')) {
		const texts = [...element.querySelectorAll(':scope > name translation')]
		const text = (texts.find((n) => n.getAttribute('lang') === language) ?? texts[0])?.getAttribute('text')
		if (text) names.set(element.getAttribute('uuid')!, text)
	}
	await Promise.all(
		Object.keys(files)
			.filter((file) => file.endsWith('.cir'))
			.map((file) =>
				engine.call(['$host', 'keepVersion'], `${root}/${uuid}/${file}`, reason, names.get(file.slice(0, -4))).catch(() => null),
			),
	)
}

interface ImportedProject {
	uuid: string
	name: string
	/** The name for the imported project, if it differs from the file's */
	rename?: string
}

/**
 * Decides how to import [project]: replacing a project with the same UUID, or as a copy with a new UUID. Renames it
 * if another project has its name. Resolves to null if the user cancels.
 */
async function chooseImport<T extends ImportedProject>(project: T): Promise<T | null> {
	const existing = engine.projects.find((p) => p.uuid === project.uuid)
	let copy = false
	if (existing) {
		const choice = await dialogs.custom<'replace' | 'copy'>((done) => (
			<DialogFrame title={t('projectExistsTitle')} onCancel={() => done(null)}>
				<div className="dialog-body">
					{t('projectExistsBefore')}
					<strong>{existing.name}</strong>
					{t('projectExistsAfter')}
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
		if (!choice) return null
		copy = choice === 'copy'
	}
	const uuid = copy ? crypto.randomUUID() : project.uuid
	const names = engine.projects.filter((p) => p.uuid !== uuid).map((p) => p.name)
	const name = uniqueName(project.name, names)
	return { ...project, uuid, ...(name !== project.name ? { rename: name } : {}) }
}

export async function openSample(uuid: string): Promise<void> {
	try {
		const projectUuid = await engine.importSample(uuid)
		if (projectUuid) await engine.openProject(projectUuid)
	} catch (e) {
		const text = navigator.onLine
			? e instanceof Error
				? e.message
				: String(e)
			: t('offline')
		engine.message('error', t('couldNotOpenExample'), text)
	}
}

/** Names of all project items of [kind], used to suggest unique names. */
export const itemNames = (kind?: ItemKind) => {
	const names: string[] = []
	const walk = (nodes: ProjectNode[] | null) =>
		nodes?.forEach((n) => (n.kind === 'folder' ? walk(n.children) : (!kind || n.kind === kind) && names.push(n.name)))
	walk(engine.items)
	return names
}

const circuitNames = () => itemNames('circuit')

/** Asks for the name of a new project item, suggesting a unique one based on [base]. */
export async function askNewItemName(title: string, kind: ItemKind, base: string, confirmLabel: string): Promise<string | null> {
	const names = itemNames(kind)
	return dialogs.prompt({
		title,
		label: t('name'),
		initial: uniqueName(base, names),
		confirmLabel,
		validate: (v) => (names.includes(v) ? t('itemExists') : null),
	})
}

export async function newCircuit(type: 'digital' | 'analog' = 'digital'): Promise<void> {
	const names = circuitNames()
	const name = await dialogs.prompt({
		title: type === 'analog' ? t('newAnalogCircuit') : t('newCircuit'),
		label: t('circuitName'),
		initial: uniqueName(type === 'analog' ? t('defaultAnalogCircuitName') : t('defaultCircuitName'), names),
		confirmLabel: t('createCircuit'),
		validate: (v) => (names.includes(v) ? t('circuitExists') : null),
	})
	if (name) engine.createCircuit(name, type)
}

export async function renameItem(item: { uuid: string; name: string; kind: ItemKind }): Promise<void> {
	const names = itemNames(item.kind).filter((n) => n !== item.name)
	const name = await dialogs.prompt({
		title: t('renameKind', kindLabel(item.kind)),
		label: t('name'),
		initial: item.name,
		confirmLabel: t('renameButton'),
		validate: (v) => (names.includes(v) ? t('itemExists') : null),
	})
	if (name && name !== item.name) engine.renameItem(item.uuid, name)
}

function flattenProjectItems(nodes: ProjectNode[] | null, into: ProjectItem[] = []): ProjectItem[] {
	nodes?.forEach((n) => (n.kind === 'folder' ? flattenProjectItems(n.children, into) : into.push(n)))
	return into
}

export async function deleteItem(item: { uuid: string; name: string; kind: ItemKind }): Promise<void> {
	const project = engine.state.project
	const inLibrary = project?.kind === 'library'
	// Circuits used as sub-circuits leave broken references behind, which the user must know before deleting
	const usages = item.kind === 'circuit' ? (JSON.parse(await engine.api.itemUsages(item.uuid)) as string[]) : []
	// The editor refuses to delete a circuit shown in the open one
	const open = engine.state.circuit?.name
	if (open && usages.includes(open)) return engine.message('info', '', t('usedInOpen', item.name, open))
	const ok = await dialogs.confirm({
		title: t('deleteKind', kindLabel(item.kind)),
		message: (
			<>
				{usages.length > 0 && (
					<p>
						<strong>{item.name}</strong>
						{usages.length === 1 ? t('usedInOne') : t('usedInMany')}
						{usages.map((name, i) => (
							<span key={name}>
								{i > 0 && (i === usages.length - 1 ? t('and') : ', ')}
								<strong>{name}</strong>
							</span>
						))}
						{t('brokenPart')}
					</p>
				)}
				{t('deleteItemBefore')}
				<strong>{item.name}</strong>
				{inLibrary ? t('deleteFromLibrary') : t('deleteFromProject')}
			</>
		),
		confirmLabel: usages.length > 0 ? t('deleteAnyway') : t('deleteButton'),
		danger: true,
	})
	if (!ok) return
	const wasOpen = engine.state.circuit?.uuid === item.uuid || engine.state.document?.uuid === item.uuid
	let fallbackUuid: string | null = null
	if (wasOpen) {
		const all = flattenProjectItems(engine.items)
		const index = all.findIndex((x) => x.uuid === item.uuid)
		const remaining = all.filter((x) => x.uuid !== item.uuid)
		const remainingCircuits = remaining.filter((x) => x.kind === 'circuit')
		const defaultCircuit = remainingCircuits.find((x) => x.isDefault)
		const neighbor =
			(index >= 0 ? all.slice(index + 1).find((x) => x.kind === 'circuit') : undefined) ??
			(index > 0 ? [...all.slice(0, index)].reverse().find((x) => x.kind === 'circuit') : undefined)
		fallbackUuid = (defaultCircuit ?? neighbor ?? remainingCircuits[0] ?? remaining[0])?.uuid ?? null
	}
	// Undo restores the project as it was before, as long as nothing else changed in the meantime
	const backup = project && !inLibrary ? await engine.exportProject(project.uuid, true) : ''
	// Kept for "Deleted circuits", also after the time to undo
	if (item.kind === 'circuit') await keepVersion('Deleted', item.uuid, item.name)
	await engine.api.deleteItem(item.uuid)
	// Refused, e.g. because it is shown in a sub-circuit looked into (the editor says why)
	if (containsItem(engine.items, item.uuid)) return
	if (wasOpen && fallbackUuid) await engine.api.openItem(fallbackUuid)
	if (!backup || !project) return
	const deleted = await engine.exportProject(project.uuid)
	offerUndo(t('deleted', item.name), async () => {
		if (engine.state.project?.uuid !== project.uuid || (await engine.exportProject(project.uuid)) !== deleted) {
			engine.message('info', '', t('cantRestore', item.name))
			return
		}
		await engine.importProject(backup)
		await engine.openProject(project.uuid)
		if (wasOpen) await engine.api.openItem(item.uuid)
	})
}

/** Like [kindLabel], capitalized for headings and badges. */
export function kindTitle(kind: ItemKind): string {
	const label = kindLabel(kind)
	return label.charAt(0).toUpperCase() + label.slice(1)
}

export function kindLabel(kind: ItemKind): string {
	return {
		circuit: t('kindCircuit'),
		truthTable: t('kindTruthTable'),
		fsm: t('kindFsm'),
		memory: t('kindMemory'),
		expression: t('kindExpression'),
		image: t('kindImage'),
	}[kind]
}

/** Exports the shown circuit (or symbol) as PNG, JPEG or SVG image, asking for size and colors. */
export function exportCircuitImage() {
	void import('./features/export/ImageExportDialog').then((m) => m.showImageExport())
}
