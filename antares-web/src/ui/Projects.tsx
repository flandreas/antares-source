import { useEffect, useState, type DragEvent } from 'react'
import { BookMarked, BookOpen, Copy, Download, FilePlus2, FolderOpen, Moon, MoreHorizontal, Pencil, Plus, Sun, Trash2, Upload } from 'lucide-react'
import { engine } from '../core/engine'
import type { ProjectNode } from '../core/types'
import { AntaresMark } from './AntaresMark'
import { DialogFrame } from './Dialogs'
import { closeAllMenus, MenuButton, type MenuEntry } from './Menu'
import {
	deleteProject,
	duplicateProject,
	exportAllProjects,
	exportProject,
	importFiles,
	importProject,
	newProject,
	openSample,
	pickFiles,
	renameProject,
} from './projectActions'
import { useEditorState, useEngine } from './hooks'
import { byRecency } from './places'
import { libraryApi, useUserLibraries } from './features/library/api'
import { editorReady } from './editorLoader'
import { t } from '../i18n/en/projects'

function countCircuits(nodes: ProjectNode[] | null): number {
	if (!nodes) return 0
	let count = 0
	for (const n of nodes) {
		if (n.kind === 'folder') count += countCircuits(n.children)
		else if (n.kind === 'circuit') count++
	}
	return count
}

const circuitCountLabel = (count: number) => t('circuitCount', count)

/** The library actions (with their dialogs and messages), loaded when needed. */
const libraryActions = () => import('./features/library/actions')

/**
 * Whether the browser is offline. `navigator.onLine` alone can be wrong (some embedded browsers always report false),
 * so it is confirmed with a request that the service worker passes to the network.
 */
async function isOffline(): Promise<boolean> {
	if (navigator.onLine) return false
	return fetch(`${import.meta.env.BASE_URL}sw.js`, { method: 'HEAD', cache: 'no-store' }).then(
		() => false,
		() => true,
	)
}

/** Lists the user's projects, custom libraries, and bundled examples. Shown full-page on first start and as a dialog via "All projects". */
export function ProjectsScreen({
	onClose,
	closable,
	dark,
	onToggleTheme,
}: {
	onClose: () => void
	closable: boolean
	dark?: boolean
	onToggleTheme?: () => void
}) {
	const allProjects = useEngine(() => engine.projects)
	const projects = byRecency(allProjects)
	const libraries = useUserLibraries()
	const state = useEditorState()
	const items = useEngine(() => engine.items)
	const currentProject = state.project
	const current = currentProject?.uuid
	const simulating = state.mode === 'simulate'
	const openCircuitCount = currentProject ? countCircuits(items) : null
	const importedUuids = new Set(projects.map((p) => p.uuid))
	const samples = engine.sampleInfos
	const [busy, setBusy] = useState<string | null>(null)
	const [circuitCounts, setCircuitCounts] = useState<Record<string, number>>({})
	// Offline, only the examples opened before (and so stored by the service worker) can be opened
	const [offline, setOffline] = useState(false)
	const [storedSamples, setStoredSamples] = useState<Set<string> | null>(null)

	useEffect(() => closeAllMenus(), [])

	useEffect(() => {
		void engine.call<Record<string, number>>(['$host', 'circuitCounts']).then(setCircuitCounts, () => {})
	}, [allProjects])

	useEffect(() => {
		const update = () => void isOffline().then(setOffline)
		update()
		window.addEventListener('online', update)
		window.addEventListener('offline', update)
		return () => {
			window.removeEventListener('online', update)
			window.removeEventListener('offline', update)
		}
	}, [])
	useEffect(() => {
		if (offline) void engine.offlineSamples().then(setStoredSamples)
	}, [offline])

	// Close once an action opened a project or library (actions can be cancelled, e.g. at a name prompt). Projects
	// open once the editor is there; imports wait for it themselves, after the file picker (see importFiles).
	const run = async (key: string, action: () => Promise<void> | void) => {
		setBusy(key)
		try {
			if (key !== 'import') await editorReady()
			await action()
		} finally {
			setBusy(null)
		}
		const opened = engine.state.project?.uuid
		if (opened && opened !== current) onClose()
	}

	// Exported projects, libraries and backups can be dropped here
	const [dropping, setDropping] = useState(false)
	const hasFiles = (e: DragEvent) => e.dataTransfer.types.includes('Files')
	const dropProps = {
		onDragOver: (e: DragEvent) => {
			if (!hasFiles(e)) return
			e.preventDefault()
			e.dataTransfer.dropEffect = 'copy'
			setDropping(true)
		},
		onDragLeave: (e: DragEvent) => {
			if (!e.currentTarget.contains(e.relatedTarget as Node | null)) setDropping(false)
		},
		onDrop: (e: DragEvent) => {
			if (!hasFiles(e)) return
			e.preventDefault()
			setDropping(false)
			const files = [...e.dataTransfer.files]
			void run('import', () => importFiles(files))
		},
	}

	const createNewLibrary = async () => {
		const { createLibrary } = await import('./features/library/LibraryManager')
		const uuid = await createLibrary()
		if (uuid) {
			await editorReady()
			await libraryApi.open(uuid)
			onClose()
		}
	}

	const projectRowMenu = (p: { uuid: string; name: string }): MenuEntry[] => [
		{ label: t('rename'), icon: <Pencil size={15} />, onSelect: () => void renameProject(p) },
		{ label: t('exportAcp'), icon: <Download size={15} />, onSelect: () => void exportProject(p) },
		{ label: t('duplicate'), icon: <Copy size={15} />, onSelect: () => void run(`copy:${p.uuid}`, () => duplicateProject(p.uuid, p.name)) },
		'separator',
		{ label: t('delete'), icon: <Trash2 size={15} />, danger: true, onSelect: () => void deleteProject(p.uuid, p.name) },
	]

	const libraryRowMenu = (lib: { uuid: string; name: string; isOpen: boolean }): MenuEntry[] => [
		{ label: t('rename'), icon: <Pencil size={15} />, onSelect: () => void libraryActions().then((a) => a.renameLibrary(lib.uuid, lib.name)) },
		{ label: t('exportAcl'), icon: <Download size={15} />, onSelect: () => void libraryActions().then((a) => a.exportLibrary(lib.uuid, lib.name)) },
		'separator',
		{
			label: t('delete'),
			icon: <Trash2 size={15} />,
			danger: true,
			disabled: lib.isOpen,
			onSelect: () => void libraryActions().then((a) => a.deleteLibrary(lib.uuid, lib.name)),
		},
	]

	const body = (
		<div className={`projects${dropping ? ' dropping' : ''}`} {...dropProps}>
			{dropping && <div className="projects-drop-hint">{t('dropFiles')}</div>}
			<div className="projects-hero">
				<AntaresMark size={34} />
				<div>
					<h1>{t('heroTitle')}</h1>
					<p>{t('heroText')}</p>
				</div>
			</div>

			<div className="projects-actions">
				<button type="button" className="btn btn-primary" onClick={() => void run('new', newProject)}>
					<FilePlus2 size={15} /> {t('newProject')}
				</button>
				<button type="button" className="btn" onClick={() => void run('import', importProject)}>
					<Upload size={15} /> {t('importProjectFile')}
				</button>
				{(projects.length > 0 || !!libraries?.length) && (
					<button type="button" className="btn" onClick={() => void exportAllProjects()} title={t('exportAllTitle')}>
						<Download size={15} /> {t('exportAll')}
					</button>
				)}
			</div>

			<div className="projects-columns">
				<div className="projects-left-col">
					<section>
						<h2>{t('yourProjects')}</h2>
						{state.saveStatus === 'unavailable' && <p className="empty-small projects-storage-warning">{t('storageUnavailable')}</p>}
						{projects.length === 0 ? (
							state.saveStatus !== 'unavailable' && <p className="empty-small">{t('noProjects')}</p>
						) : (
							<ul className="project-list">
								{projects.map((p) => {
									const isCurrent = currentProject?.kind === 'project' && p.uuid === current
									const circuits = isCurrent ? openCircuitCount : (circuitCounts[p.uuid] ?? null)
									return (
										<li key={p.uuid} className={isCurrent ? 'current' : ''}>
											<button
												type="button"
												className="project-open"
												onClick={() => (isCurrent ? onClose() : void run(p.uuid, () => engine.openProject(p.uuid)))}
											>
												<FolderOpen size={16} />
												<span className="truncate">{p.name}</span>
												{circuits !== null && <span className="project-meta">{circuitCountLabel(circuits)}</span>}
												{isCurrent && <span className="pill">{t('open')}</span>}
											</button>
											<MenuButton
												entries={() => projectRowMenu(p)}
												className="icon-btn small row-menu"
												title={t('actionsFor', p.name)}
												ariaLabel={t('moreActionsFor', p.name)}
												align="right"
											>
												<MoreHorizontal size={15} />
											</MenuButton>
										</li>
									)
								})}
							</ul>
						)}
					</section>

					<section className="projects-libraries-section">
						<div className="projects-section-head">
							<h2>{t('yourLibraries')}</h2>
							<div className="projects-section-actions">
								<button type="button" className="link-btn" onClick={() => void createNewLibrary()}>
									<Plus size={13} /> {t('new')}
								</button>
								<button type="button" className="link-btn" onClick={() => void pickFiles('.acl')}>
									<Upload size={13} /> {t('import')}
								</button>
							</div>
						</div>
						{libraries === undefined ? null : libraries.length === 0 ? (
							<p className="empty-small">{t('noLibraries')}</p>
						) : (
							<ul className="project-list">
								{libraries.map((lib) => {
									const isCurrent = lib.isOpen || (currentProject?.kind === 'library' && lib.uuid === current)
									const circuits = isCurrent ? openCircuitCount : null
									return (
										<li key={lib.uuid} className={isCurrent ? 'current' : ''}>
											<button
												type="button"
												className="project-open"
												disabled={!isCurrent && simulating}
												onClick={() => (isCurrent ? onClose() : void run(lib.uuid, () => libraryApi.open(lib.uuid)))}
											>
												<BookMarked size={16} className="library-row-icon" />
												<span className="truncate">{lib.name}</span>
												<span className="badge badge-library">{t('libraryBadge')}</span>
												{circuits !== null && <span className="project-meta">{circuitCountLabel(circuits)}</span>}
												{isCurrent && <span className="pill">{t('open')}</span>}
											</button>
											<MenuButton
												entries={() => libraryRowMenu(lib)}
												className="icon-btn small row-menu"
												title={t('actionsFor', lib.name)}
												ariaLabel={t('moreActionsFor', lib.name)}
												align="right"
											>
												<MoreHorizontal size={15} />
											</MenuButton>
										</li>
									)
								})}
							</ul>
						)}
					</section>
				</div>

				<section>
					<h2>{t('examples')}</h2>
					{offline && <p className="empty-small">{t('offline')}</p>}
					<ul className="sample-list">
						{samples.map((s) => {
							const isCurrent = currentProject?.kind === 'project' && s.uuid === current
							const imported = importedUuids.has(s.uuid)
							const unavailable = offline && !imported && !storedSamples?.has(s.uuid)
							return (
								<li key={s.uuid}>
									<button
										type="button"
										className={`sample${unavailable ? ' unavailable' : ''}`}
										disabled={busy !== null || unavailable}
										title={unavailable ? t('needsInternet') : undefined}
										onClick={() => {
											if (isCurrent) onClose()
											else if (imported) void run(s.uuid, () => engine.openProject(s.uuid))
											else void run(s.uuid, () => openSample(s.uuid))
										}}
									>
										<BookOpen size={16} />
										<span className="sample-text">
											<span className="sample-title-row">
												<strong>{s.name}</strong>
												{isCurrent ? (
													<span className="pill">{t('open')}</span>
												) : imported ? (
													<span className="pill">{t('imported')}</span>
												) : null}
											</span>
											{s.description && <span className="subtle">{s.description}</span>}
										</span>
										{busy === s.uuid && <span className="spinner" />}
									</button>
								</li>
							)
						})}
					</ul>
				</section>
			</div>
		</div>
	)

	if (!closable) {
		return (
			<div className="projects-home">
				<header className="projects-home-header">
					<div className="projects-home-brand">
						<AntaresMark size={20} />
						<span>Antares</span>
					</div>
					{onToggleTheme && (
						<button type="button" className="icon-btn" onClick={onToggleTheme} title={dark ? t('lightTheme') : t('darkTheme')} aria-label={dark ? t('lightTheme') : t('darkTheme')}>
							{dark ? <Sun size={17} /> : <Moon size={17} />}
						</button>
					)}
				</header>
				<main className="projects-home-main">{body}</main>
			</div>
		)
	}

	return (
		<DialogFrame title={t('projectsTitle')} onCancel={onClose} closable wide>
			{body}
		</DialogFrame>
	)
}
