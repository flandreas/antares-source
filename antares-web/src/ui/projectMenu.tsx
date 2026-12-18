// The project and export menus of the top bar, also listed by the command search.
import { Copy, Download, FilePlus2, FolderOpen, Image, Pencil, Trash2, Upload } from 'lucide-react'
import { engine } from '../core/engine'
import type { EditorState } from '../core/types'
import type { MenuEntry } from './Menu'
import { exportMenuActions, projectMenuActions } from './features/registry'
import { closeLibrary, exportLibrary, renameLibrary } from './features/library/actions'
import { recentProjects } from './places'
import { deleteProject, duplicateProject, exportCircuitImage, exportProject, importProject, newProject, renameProject } from './projectActions'

/** Shows the projects screen. */
export const PROJECTS_SHORTCUT = 'Mod+Alt+O'

/** Exports the open project, or the open library, as file. */
export function exportOpen() {
	const project = engine.state.project
	if (project?.kind === 'library') void exportLibrary(project.uuid, project.name)
	else void exportProject()
}

/** Entries of the Export menu for the active circuit/document and printable project views. */
export function exportMenuEntries(state: EditorState): MenuEntry[] {
	const circuitActions = exportMenuActions.filter((a) => a.scope !== 'project')
	const projectActions = exportMenuActions.filter((a) => a.scope === 'project')
	const toEntry = (a: (typeof exportMenuActions)[number]): MenuEntry => ({
		label: a.label,
		icon: a.icon,
		disabled: !a.enabled(state),
		onSelect: () => void a.run(),
	})
	return [
		{ heading: state.circuit ? `Circuit “${state.circuit.name}”` : 'Active circuit' },
		{
			label: 'Export circuit image…',
			icon: <Image size={15} />,
			disabled: !state.circuit || !!state.document,
			onSelect: exportCircuitImage,
		},
		...circuitActions.map(toEntry),
		...(projectActions.length > 0
			? (['separator', { heading: state.project?.kind === 'library' ? 'Library' : 'Project' }, ...projectActions.map(toEntry)] as MenuEntry[])
			: []),
	]
}

/** Entries of the project menu; [showProjects] opens the project picker. */
export function projectMenuEntries(state: EditorState, showProjects: () => void): MenuEntry[] {
	const project = state.project
	const isLibrary = project?.kind === 'library'
	// Recently opened projects, most recent first
	const others = recentProjects()
		.filter((uuid) => uuid !== project?.uuid)
		.map((uuid) => engine.projects.find((p) => p.uuid === uuid))
		.filter((p) => p !== undefined)
	return [
		{ label: 'New project…', icon: <FilePlus2 size={15} />, onSelect: () => void newProject() },
		{ label: 'Open project…', icon: <FolderOpen size={15} />, shortcut: PROJECTS_SHORTCUT, onSelect: showProjects },
		...(others.length > 0
			? ([{ heading: 'Recent' }, ...others.slice(0, 6).map((p) => ({ label: p.name, onSelect: () => void engine.openProject(p.uuid) }))] as MenuEntry[])
			: []),
		'separator',
		...(isLibrary && project
			? ([
					{ label: 'Rename library…', icon: <Pencil size={15} />, onSelect: () => void renameLibrary(project.uuid, project.name) },
					{ label: 'Export library (.acl)', icon: <Download size={15} />, onSelect: exportOpen },
					{ label: 'Close library', icon: <FolderOpen size={15} />, onSelect: () => void closeLibrary() },
				] as MenuEntry[])
			: ([
					{ label: 'Rename project…', icon: <Pencil size={15} />, disabled: !project, onSelect: () => void renameProject() },
					{
						label: 'Duplicate project…',
						icon: <Copy size={15} />,
						disabled: !project,
						onSelect: () => project && void duplicateProject(project.uuid, project.name),
					},
					{ label: 'Export project (.acp)', icon: <Download size={15} />, disabled: !project, onSelect: exportOpen },
				] as MenuEntry[])),
		{ label: 'Import project (.acp)…', icon: <Upload size={15} />, onSelect: () => void importProject() },
		...projectMenuActions.map((a): MenuEntry => ({ label: a.label, icon: a.icon, disabled: !a.enabled(state), onSelect: () => void a.run() })),
		'separator',
		...(isLibrary
			? []
			: ([
					{
						label: 'Delete project…',
						icon: <Trash2 size={15} />,
						danger: true,
						disabled: !project,
						onSelect: async () => {
							if (project && (await deleteProject(project.uuid, project.name))) showProjects()
						},
					},
				] as MenuEntry[])),
	]
}
