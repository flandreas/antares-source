// User-facing project and circuit operations with their dialogs.
import { engine } from '../core/engine'
import { dialogs } from './Dialogs'
import { showImageExport } from './features/export/ImageExportDialog'
import { acpToProject, projectToAcp } from '../core/projectFile'
import type { ItemKind, ProjectItem, ProjectNode } from '../core/types'

function uniqueName(base: string, existing: string[]): string {
	if (!existing.includes(base)) return base
	let i = 2
	while (existing.includes(`${base} ${i}`)) i++
	return `${base} ${i}`
}

export async function newProject(): Promise<void> {
	const names = engine.projects.map((p) => p.name)
	const name = await dialogs.prompt({
		title: 'New project',
		label: 'Project name',
		initial: uniqueName('My project', names),
		confirmLabel: 'Create project',
		validate: (v) => (names.includes(v) ? 'A project with this name already exists.' : null),
	})
	if (!name) return
	const uuid = await engine.createProject(name)
	if (uuid) localStorage.setItem('antares.lastProject', uuid)
}

export async function renameProject(target?: { uuid: string; name: string }): Promise<void> {
	const project = target ?? engine.state.project
	if (!project) return
	const names = engine.projects.filter((p) => p.uuid !== project.uuid).map((p) => p.name)
	const name = await dialogs.prompt({
		title: 'Rename project',
		label: 'Project name',
		initial: project.name,
		confirmLabel: 'Rename',
		validate: (v) => (names.includes(v) ? 'A project with this name already exists.' : null),
	})
	if (name && name !== project.name) engine.renameProject(project.uuid, name)
}

/** Copies project [uuid] under a new name and opens the copy, e.g. to experiment with a sample. */
export async function duplicateProject(uuid: string, currentName: string): Promise<void> {
	const names = engine.projects.map((p) => p.name)
	const name = await dialogs.prompt({
		title: 'Duplicate project',
		label: 'Name of the copy',
		initial: uniqueName(`${currentName} copy`, names),
		confirmLabel: 'Duplicate',
		validate: (v) => (names.includes(v) ? 'A project with this name already exists.' : null),
	})
	if (!name) return
	const copy = await engine.duplicateProject(uuid, name)
	if (copy) await engine.openProject(copy)
}

export async function deleteProject(uuid: string, name: string): Promise<boolean> {
	const ok = await dialogs.confirm({
		title: 'Delete project',
		message: (
			<>
				Delete <strong>{name}</strong> and all its circuits from this browser? This cannot be undone. Export the
				project first if you want to keep a copy.
			</>
		),
		confirmLabel: 'Delete project',
		danger: true,
	})
	if (ok) await engine.deleteProject(uuid)
	return ok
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

export async function exportProject(target?: { uuid: string; name: string }) {
	// TODO: exportProject(uuid) engine API would avoid opening a closed project first
	if (target && engine.state.project?.uuid !== target.uuid) {
		await engine.openProject(target.uuid)
	}
	const project = engine.state.project
	if (!project) return
	const json = await engine.exportProject()
	if (!json) return
	const safe = project.name.replace(/[^\w\- ]+/g, '').trim() || 'project'
	const fileName = `${safe}.acp`
	download(fileName, await projectToAcp(json), 'application/zip')
	engine.message('success', '', `Exported ${fileName}`)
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
				const { json, name, uuid: projectUuid } = await acpToProject(new Uint8Array(await file.arrayBuffer()))
				if (engine.projects.some((p) => p.uuid === projectUuid)) {
					const replace = await dialogs.confirm({
						title: 'Replace project?',
						message: (
							<>
								A project <strong>{name}</strong> already exists in this browser. Importing replaces it with
								the version from the file.
							</>
						),
						confirmLabel: 'Replace',
						danger: true,
					})
					if (!replace) return resolve()
				}
				const uuid = await engine.importProject(json)
				if (uuid) {
					await engine.openProject(uuid)
					engine.message('success', '', `Imported “${name}”`)
				}
			} catch {
				engine.message('error', 'Import failed', 'The file is not an Antares project (.acp).')
			}
			resolve()
		}
		input.click()
	})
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
			: "You're offline. Examples you haven't opened before need an internet connection."
		engine.message('error', 'Could not open example', text)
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
		label: 'Name',
		initial: uniqueName(base, names),
		confirmLabel,
		validate: (v) => (names.includes(v) ? 'An item with this name already exists.' : null),
	})
}

export async function newCircuit(type: 'digital' | 'analog' = 'digital'): Promise<void> {
	const names = circuitNames()
	const name = await dialogs.prompt({
		title: type === 'analog' ? 'New analog circuit' : 'New circuit',
		label: 'Circuit name',
		initial: uniqueName(type === 'analog' ? 'Analog circuit' : 'Circuit', names),
		confirmLabel: 'Create circuit',
		validate: (v) => (names.includes(v) ? 'A circuit with this name already exists.' : null),
	})
	if (name) engine.createCircuit(name, type)
}

export async function renameItem(item: { uuid: string; name: string; kind: ItemKind }): Promise<void> {
	const names = itemNames(item.kind).filter((n) => n !== item.name)
	const name = await dialogs.prompt({
		title: `Rename ${kindLabel(item.kind)}`,
		label: 'Name',
		initial: item.name,
		confirmLabel: 'Rename',
		validate: (v) => (names.includes(v) ? 'An item with this name already exists.' : null),
	})
	if (name && name !== item.name) engine.renameItem(item.uuid, name)
}

function flattenProjectItems(nodes: ProjectNode[] | null, into: ProjectItem[] = []): ProjectItem[] {
	nodes?.forEach((n) => (n.kind === 'folder' ? flattenProjectItems(n.children, into) : into.push(n)))
	return into
}

export async function deleteItem(item: { uuid: string; name: string; kind: ItemKind }): Promise<void> {
	// Circuits used as sub-circuits leave broken references behind, which the user must know before deleting
	const usages = item.kind === 'circuit' ? (JSON.parse(await engine.api.itemUsages(item.uuid)) as string[]) : []
	const ok = await dialogs.confirm({
		title: `Delete ${kindLabel(item.kind)}`,
		message: (
			<>
				{usages.length > 0 && (
					<p>
						<strong>{item.name}</strong> is used as a sub-circuit in {usages.length === 1 ? 'the circuit' : 'these circuits'}{' '}
						{usages.map((name, i) => (
							<span key={name}>
								{i > 0 && (i === usages.length - 1 ? ' and ' : ', ')}
								<strong>{name}</strong>
							</span>
						))}
						. They will show a broken part where it was.
					</p>
				)}
				Delete <strong>{item.name}</strong> from this project? This cannot be undone.
			</>
		),
		confirmLabel: usages.length > 0 ? 'Delete anyway' : 'Delete',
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
	await engine.api.deleteItem(item.uuid)
	if (wasOpen && fallbackUuid) engine.openItem(fallbackUuid)
}

/** Like [kindLabel], capitalized for headings and badges. */
export function kindTitle(kind: ItemKind): string {
	const label = kindLabel(kind)
	return label.charAt(0).toUpperCase() + label.slice(1)
}

export function kindLabel(kind: ItemKind): string {
	return {
		circuit: 'circuit',
		truthTable: 'truth table',
		fsm: 'state machine',
		memory: 'memory',
		expression: 'expression',
		image: 'image',
	}[kind]
}

/** Exports the shown circuit (or symbol) as PNG, JPEG or SVG image, asking for size and colors. */
export function exportCircuitImage() {
	void showImageExport()
}
