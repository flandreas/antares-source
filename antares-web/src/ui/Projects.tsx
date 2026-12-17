import { useEffect, useState } from 'react'
import { BookOpen, Copy, FilePlus2, FolderOpen, Moon, Sun, Trash2, Upload } from 'lucide-react'
import { engine, type SampleInfo } from '../core/engine'
import { AntaresMark } from './TopBar'
import { DialogFrame } from './Dialogs'
import { deleteProject, duplicateProject, importProject, newProject, openSample } from './projectActions'
import { useEngineVersion } from './hooks'

/** Lists the user's projects and the bundled examples. Shown full-page on first start and as a dialog via "All projects". */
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
	useEngineVersion()
	const projects = engine.projects
	const current = engine.state.project?.uuid
	const [samples, setSamples] = useState<SampleInfo[] | null>(null)
	const [busy, setBusy] = useState<string | null>(null)

	useEffect(() => {
		engine.samples().then(setSamples, () => setSamples([]))
	}, [])

	// Close once an action opened a project (actions can be cancelled, e.g. at a name prompt)
	const run = async (key: string, action: () => Promise<void> | void) => {
		setBusy(key)
		try {
			await action()
		} finally {
			setBusy(null)
		}
		const opened = engine.state.project?.uuid
		if (opened && opened !== current) onClose()
	}

	const body = (
		<div className="projects">
			<div className="projects-hero">
				<AntaresMark size={34} />
				<div>
					<h1>Antares circuit editor</h1>
					<p>Design digital and analog circuits, then bring them to life in the simulator. Your projects are stored in this browser.</p>
				</div>
			</div>

			<div className="projects-actions">
				<button type="button" className="btn btn-primary" onClick={() => void run('new', newProject)}>
					<FilePlus2 size={15} /> New project
				</button>
				<button type="button" className="btn" onClick={() => void run('import', importProject)}>
					<Upload size={15} /> Import project file
				</button>
			</div>

			<div className="projects-columns">
				<section>
					<h3>Your projects</h3>
					{projects.length === 0 ? (
						<p className="empty-small">No projects yet. Create one, or start from an example.</p>
					) : (
						<ul className="project-list">
							{projects.map((p) => (
								<li key={p.uuid} className={p.uuid === current ? 'current' : ''}>
									<button
										type="button"
										className="project-open"
										onClick={() => (p.uuid === current ? onClose() : void run(p.uuid, () => engine.openProject(p.uuid)))}
									>
										<FolderOpen size={16} />
										<span className="truncate">{p.name}</span>
										{p.uuid === current && <span className="pill">Open</span>}
									</button>
									<button
										type="button"
										className="icon-btn small"
										title={`Duplicate “${p.name}”`}
										aria-label={`Duplicate ${p.name}`}
										onClick={() => void run(`copy:${p.uuid}`, () => duplicateProject(p.uuid, p.name))}
									>
										<Copy size={14} />
									</button>
									<button
										type="button"
										className="icon-btn small"
										title={`Delete “${p.name}”`}
										aria-label={`Delete ${p.name}`}
										onClick={() => void deleteProject(p.uuid, p.name)}
									>
										<Trash2 size={14} />
									</button>
								</li>
							))}
						</ul>
					)}
				</section>
				<section>
					<h3>Examples</h3>
					{samples === null ? (
						<p className="empty-small">Loading examples…</p>
					) : (
						<ul className="sample-list">
							{samples.map((s) => (
								<li key={s.uuid}>
									<button
										type="button"
										className="sample"
										disabled={busy !== null}
										onClick={() => void run(s.uuid, () => openSample(s.uuid))}
									>
										<BookOpen size={16} />
										<span className="sample-text">
											<strong>{s.name}</strong>
											{s.description && <span className="subtle">{s.description}</span>}
										</span>
										{busy === s.uuid && <span className="spinner" />}
									</button>
								</li>
							))}
						</ul>
					)}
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
						<button type="button" className="icon-btn" onClick={onToggleTheme} title={dark ? 'Light theme' : 'Dark theme'} aria-label={dark ? 'Light theme' : 'Dark theme'}>
							{dark ? <Sun size={17} /> : <Moon size={17} />}
						</button>
					)}
				</header>
				<main className="projects-home-main">{body}</main>
			</div>
		)
	}

	return (
		<DialogFrame title="Projects" onCancel={onClose} closable wide>
			{body}
		</DialogFrame>
	)
}
