import { AlertTriangle, ChevronDown, FolderOpen, Keyboard, Moon, Pencil, Play, Redo2, Settings, Sun, Undo2 } from 'lucide-react'
import { engine } from '../core/engine'
import type { EditorState } from '../core/types'
import { command } from './commands'
import { formatShortcut } from './hooks'
import { MenuButton } from './Menu'
import { MenuBar, type MenuBarActions } from './MenuBar'
import { renameItem, kindTitle } from './projectActions'
import { exportOpen, projectMenuEntries } from './projectMenu'

interface TopBarProps {
	state: EditorState
	dark: boolean
	onToggleTheme: () => void
	onShowShortcuts: () => void
	onShowProjects: () => void
	onShowPreferences: () => void
	menuActions: MenuBarActions
}

const SAVE_LABELS = { saved: 'Saved', saving: 'Saving…', failed: 'Not saved' } as const

export function TopBar({ state, dark, onToggleTheme, onShowShortcuts, onShowProjects, onShowPreferences, menuActions }: TopBarProps) {
	const simulating = state.mode === 'simulate'
	const project = state.project

	const undo = command('undo')
	const redo = command('redo')

	return (
		<header className="topbar">
			<div className="topbar-left">
				<button type="button" className="brand" onClick={onShowProjects} title="All projects">
					<AntaresMark />
					<span>Antares</span>
				</button>
				<MenuBar state={state} actions={menuActions} />
				<span className="topbar-divider" />
				<MenuButton
					entries={() => projectMenuEntries(state, onShowProjects)}
					className="btn btn-ghost project-btn"
					title={project ? `${project.kind === 'library' ? 'Library' : 'Project'}: ${project.name}` : 'Project'}
				>
					<FolderOpen size={15} className="project-icon" />
					<span className="truncate">{project?.name ?? 'No project'}</span>
					<ChevronDown size={14} />
				</MenuButton>
				{(state.circuit || state.document) && (
					<>
						<span className="crumb-sep">/</span>
						<button
							type="button"
							className="btn btn-ghost circuit-name"
							title={`${state.circuit?.name ?? state.document?.name} · click to rename`}
							disabled={simulating}
							onClick={() => {
								const open = state.circuit
									? { uuid: state.circuit.uuid, name: state.circuit.name, kind: 'circuit' as const }
									: state.document
								if (open) void renameItem(open)
							}}
						>
							<span className="truncate">{state.circuit?.name ?? state.document?.name}</span>
						</button>
						{state.circuit?.type === 'Analog' && <span className="badge">Analog</span>}
						{state.document && <span className="badge">{kindTitle(state.document.kind)}</span>}
					</>
				)}
			</div>

			<div className="topbar-center">
				<div className="segmented" role="tablist" aria-label="Mode">
					<button
						type="button"
						role="tab"
						aria-selected={!simulating}
						className={!simulating ? 'selected' : ''}
						onClick={() => engine.setSimulating(false)}
						disabled={!state.circuit}
					>
						<Pencil size={14} /> <span className="seg-label">Edit</span>
					</button>
					<button
						type="button"
						role="tab"
						aria-selected={simulating}
						className={simulating ? 'selected run' : ''}
						onClick={() => engine.setSimulating(true)}
						disabled={!state.circuit}
						title={`Simulate (${formatShortcut('Mod+Enter')})`}
					>
						<Play size={14} /> <span className="seg-label">Simulate</span>
					</button>
				</div>
			</div>

			<div className="topbar-right">
				{project && (
					<span role="status" className="save-status-wrap">
						{state.saveStatus === 'failed' ? (
							<button
								type="button"
								className="save-status failed"
								onClick={exportOpen}
								title={`Your changes could not be stored in this browser${engine.saveErrorMessage ? ` (${engine.saveErrorMessage})` : ''}. Antares keeps retrying; export the ${project.kind === 'library' ? 'library' : 'project'} to keep a copy.`}
							>
								<AlertTriangle size={14} />
								<span className="save-label">{SAVE_LABELS.failed}</span>
							</button>
						) : (
							<span className={`save-status ${state.saveStatus}`}>{SAVE_LABELS[state.saveStatus]}</span>
						)}
					</span>
				)}
				<button
					type="button"
					className="icon-btn"
					disabled={!undo.enabled(state)}
					onClick={undo.run}
					title={`Undo${state.undoLabel ? ` ${state.undoLabel}` : ''} (${formatShortcut('Mod+Z')})`}
				>
					<Undo2 size={17} />
				</button>
				<button
					type="button"
					className="icon-btn"
					disabled={!redo.enabled(state)}
					onClick={redo.run}
					title={`Redo${state.redoLabel ? ` ${state.redoLabel}` : ''} (${formatShortcut('Mod+Shift+Z')})`}
				>
					<Redo2 size={17} />
				</button>
				<span className="topbar-divider" />
				<button type="button" className="icon-btn optional" onClick={onShowShortcuts} title="Keyboard shortcuts (?)">
					<Keyboard size={17} />
				</button>
				<button type="button" className="icon-btn optional" onClick={onToggleTheme} title={dark ? 'Light theme' : 'Dark theme'}>
					{dark ? <Sun size={17} /> : <Moon size={17} />}
				</button>
				<button type="button" className="icon-btn" onClick={onShowPreferences} title="Preferences">
					<Settings size={17} />
				</button>
			</div>
		</header>
	)
}

/** The Antares mark: a bright star with a soft halo. */
export function AntaresMark({ size = 20 }: { size?: number }) {
	return (
		<svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" className="mark">
			<circle cx="12" cy="12" r="10" fill="var(--accent)" opacity="0.16" />
			<path d="M12 3.5 13.9 10.1 20.5 12 13.9 13.9 12 20.5 10.1 13.9 3.5 12 10.1 10.1Z" fill="var(--accent)" />
		</svg>
	)
}
