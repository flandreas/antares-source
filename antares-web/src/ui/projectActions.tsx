// User-facing project and circuit operations with their dialogs.
import { engine } from '../core/engine'
import { DialogFrame, dialogs } from './Dialogs'
import type { ItemKind, ProjectItem, ProjectNode } from '../core/types'
import { showToast } from './Toasts'
import { keepVersion } from './features/history'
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
	return safe || fallback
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
	const backup = await engine.exportProject(uuid)
	await engine.deleteProject(uuid)
	await engine.call(['$host', 'removeFiles'], `projects/${uuid}/`)
	if (backup) {
		offerUndo(t('deleted', name), async () => {
			const { uuid: restored } = await engine.importProject(backup)
			if (restored && wasOpen) await engine.openProject(restored)
		})
	}
	return true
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

/** Downloads all projects as one zip archive of `.acp` files, e.g. as a backup. */
export async function exportAllProjects() {
	const { projectToAcp } = await projectFile()
	const { zipAsync } = await import('../core/zip')
	const files: Record<string, Uint8Array> = {}
	for (const project of engine.projects) {
		const json = await engine.exportProject(project.uuid)
		if (!json) continue
		const base = fileNameOf(project.name, 'project')
		let fileName = `${base}.acp`
		for (let i = 2; fileName in files; i++) fileName = `${base} ${i}.acp`
		// .acp files are compressed already
		files[fileName] = await projectToAcp(json)
	}
	const date = new Date().toISOString().slice(0, 10)
	download(t('allProjectsFile', date), await zipAsync(files, 0), 'application/zip')
	engine.message('success', '', t('exportedProjects', Object.keys(files).length))
}

/** Lets the user pick an exported project file, imports and opens it. */
export function importProject(): Promise<void> {
	return new Promise((resolve) => {
		const input = document.createElement('input')
		input.type = 'file'
		input.accept = '.acp'
		input.onchange = async () => {
			const file = input.files?.[0]
			if (!file) return resolve()
			try {
				const { acpToProject } = await projectFile()
				const { json, name } = await acpToProject(new Uint8Array(await file.arrayBuffer()))
				const project = await chooseImport(JSON.parse(json) as ImportedProject)
				if (!project) return resolve()
				const { uuid, error } = await engine.importProject(JSON.stringify(project))
				if (uuid) {
					await engine.openProject(uuid)
					engine.message('success', '', t('importedProject', project.rename ?? name))
				} else {
					engine.message('error', t('importFailed'), error ?? t('notImported'))
				}
			} catch (e) {
				const { ImportError } = await projectFile()
				const text = e instanceof ImportError ? e.message : t('notAcp')
				engine.message('error', t('importFailed'), text)
			}
			resolve()
		}
		input.click()
	})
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
					<button type="button" className="btn" onClick={() => done('copy')}>
						{t('importAsCopy')}
					</button>
					<button type="button" className="btn btn-danger" autoFocus onClick={() => done('replace')}>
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
	const backup = project && !inLibrary ? await engine.exportProject(project.uuid) : ''
	// Kept for "Deleted circuits", also after the time to undo
	if (item.kind === 'circuit') await keepVersion('Deleted', item.uuid, item.name)
	await engine.api.deleteItem(item.uuid)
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
