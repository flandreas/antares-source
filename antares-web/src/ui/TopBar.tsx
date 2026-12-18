import { useEffect, useRef, useState } from 'react'
import { AlertTriangle, ChevronDown, Cpu, Download, FolderOpen, Image as ImageIcon, Keyboard, MemoryStick, Moon, Pencil, Play, Plus, Redo2, Search, Settings, Sigma, Sun, Table2, Undo2, Waves, Workflow } from 'lucide-react'
import { engine } from '../core/engine'
import type { EditorState, ItemKind, ProjectItem, ProjectNode } from '../core/types'
import { command, startSimulation } from './commands'
import { showCommandPalette } from './features/find/CommandPalette'
import { formatShortcut } from './hooks'
import { focusActiveCanvas, MenuButton, type MenuEntry } from './Menu'
import { MenuBar, type MenuBarActions } from './MenuBar'
import { itemNames, kindTitle } from './projectActions'
import { exportMenuEntries, exportOpen, projectMenuEntries } from './projectMenu'
import { t as common } from '../i18n/en/common'
import { t } from '../i18n/en/menus'

interface TopBarProps {
	state: EditorState
	dark: boolean
	onToggleTheme: () => void
	onShowShortcuts: () => void
	onShowProjects: () => void
	onShowPreferences: () => void
	menuActions: MenuBarActions
}

const SAVE_LABELS = { saved: 'saved', saving: 'saving', failed: 'notSaved', unavailable: 'notSaved' } as const

function flattenItems(nodes: ProjectNode[] | null, folder = ''): Array<{ item: ProjectItem; folder: string }> {
	if (!nodes) return []
	const out: Array<{ item: ProjectItem; folder: string }> = []
	for (const n of nodes) {
		if (n.kind === 'folder') out.push(...flattenItems(n.children, folder ? `${folder} / ${n.name}` : n.name))
		else out.push({ item: n, folder })
	}
	return out
}

function itemIcon(item: ProjectItem) {
	if (item.kind === 'circuit' && item.type === 'Analog') return <Waves size={14} />
	const icons: Record<ItemKind, JSX.Element> = {
		circuit: <Cpu size={14} />,
		truthTable: <Table2 size={14} />,
		fsm: <Workflow size={14} />,
		memory: <MemoryStick size={14} />,
		expression: <Sigma size={14} />,
		image: <ImageIcon size={14} />,
	}
	return icons[item.kind]
}

function uniqueCircuitName(): string {
	const existing = itemNames('circuit')
	let i = 1
	while (existing.includes(common('circuitName', i))) i++
	return common('circuitName', i)
}

/** Header circuit/document switcher dropdown with inline renaming instead of a modal dialog. */
function CircuitSwitcher({ state }: { state: EditorState }) {
	const open = state.circuit
		? { uuid: state.circuit.uuid, name: state.circuit.name, kind: 'circuit' as const }
		: state.document
			? { uuid: state.document.uuid, name: state.document.name, kind: state.document.kind }
			: null
	const simulating = state.mode === 'simulate'
	const [editing, setEditing] = useState(false)
	const [draft, setDraft] = useState('')
	const inputRef = useRef<HTMLInputElement>(null)
	const cancelled = useRef(false)

	useEffect(() => {
		setEditing(false)
	}, [open?.uuid])

	useEffect(() => {
		if (editing) {
			inputRef.current?.focus()
			inputRef.current?.select()
		}
	}, [editing])

	if (!open) return null

	const startRename = () => {
		if (simulating) return
		cancelled.current = false
		setDraft(open.name)
		setEditing(true)
	}

	const commit = () => {
		setEditing(false)
		if (cancelled.current) {
			cancelled.current = false
			return
		}
		const trimmed = draft.trim()
		if (!trimmed || trimmed === open.name) return
		const others = itemNames(open.kind).filter((n) => n !== open.name)
		if (others.includes(trimmed)) {
			engine.message('warning', t('rename'), t('nameTaken'))
			return
		}
		engine.renameItem(open.uuid, trimmed)
		focusActiveCanvas()
	}

	if (editing) {
		return (
			<input
				ref={inputRef}
				className="input header-rename-input"
				aria-label={t('circuitNameLabel')}
				value={draft}
				onChange={(e) => setDraft(e.target.value)}
				onBlur={commit}
				onKeyDown={(e) => {
					e.stopPropagation()
					if (e.key === 'Enter') {
						e.preventDefault()
						e.currentTarget.blur()
					} else if (e.key === 'Escape') {
						e.preventDefault()
						cancelled.current = true
						setEditing(false)
						focusActiveCanvas()
					}
				}}
			/>
		)
	}

	const switcherEntries = (): MenuEntry[] => {
		const entries: MenuEntry[] = []
		const flat = flattenItems(engine.items)
		let lastFolder = ''
		for (const { item, folder } of flat) {
			if (folder !== lastFolder) {
				if (folder) entries.push({ heading: folder })
				else if (entries.length > 0) entries.push('separator')
				lastFolder = folder
			}
			entries.push({
				label: item.name,
				icon: itemIcon(item),
				checked: item.isOpen,
				onSelect: () => {
					if (!item.isOpen) engine.openItem(item.uuid)
				},
			})
		}
		entries.push('separator')
		entries.push({
			label: t('rename'),
			icon: <Pencil size={14} />,
			disabled: simulating,
			onSelect: startRename,
		})
		entries.push({
			label: t('newCircuit'),
			icon: <Plus size={14} />,
			disabled: simulating,
			onSelect: () => {
				engine.createCircuit(uniqueCircuitName(), 'digital')
			},
		})
		return entries
	}

	return (
		<MenuButton
			entries={switcherEntries}
			className="btn btn-ghost circuit-name"
			title={simulating ? open.name : t('switchCircuit', open.name)}
			disabled={simulating}
			returnFocusToCanvas
		>
			<span className="truncate">{open.name}</span>
			{!simulating && <ChevronDown size={13} className="circuit-chevron" />}
		</MenuButton>
	)
}

export function TopBar({ state, dark, onToggleTheme, onShowShortcuts, onShowProjects, onShowPreferences, menuActions }: TopBarProps) {
	const simulating = state.mode === 'simulate'
	const project = state.project

	const undo = command('undo')
	const redo = command('redo')

	return (
		<header className="topbar">
			<h1 className="sr-only">{state.circuit?.name ?? state.document?.name ?? 'Antares'}</h1>
			<div className="topbar-left">
				<button type="button" className="brand" onClick={onShowProjects} title={t('allProjects')}>
					<AntaresMark />
					<span>Antares</span>
				</button>
				<MenuBar state={state} actions={menuActions} />
				<span className="topbar-divider" />
				<MenuButton
					entries={() => projectMenuEntries(state, onShowProjects)}
					className="btn btn-ghost project-btn"
					plain
					title={project ? (project.kind === 'library' ? t('libraryTitle', project.name) : t('projectTitle', project.name)) : t('project')}
					returnFocusToCanvas
				>
					<FolderOpen size={15} className="project-icon" />
					<span className="truncate">{project?.name ?? t('noProject')}</span>
					<ChevronDown size={14} />
				</MenuButton>
				{project?.kind === 'library' && <span className="badge badge-library">{t('library')}</span>}
				{(state.circuit || state.document) && (
					<>
						<span className="crumb-sep">/</span>
						<CircuitSwitcher state={state} />
						{state.circuit?.type === 'Analog' && <span className="badge">{t('analog')}</span>}
						{state.document && <span className="badge badge-kind">{kindTitle(state.document.kind)}</span>}
					</>
				)}
			</div>

			<div className="topbar-center">
				<div className="segmented" role="tablist" aria-label={t('mode')}>
					<button
						type="button"
						role="tab"
						aria-label={t('edit')}
						aria-selected={!simulating}
						className={!simulating ? 'selected' : ''}
						onClick={() => engine.setSimulating(false)}
						disabled={!state.circuit}
						title={t('edit')}
					>
						<Pencil size={14} /> <span className="seg-label">{t('edit')}</span>
					</button>
					<button
						type="button"
						role="tab"
						aria-label={t('simulateMode')}
						aria-selected={simulating}
						className={simulating ? 'selected run' : ''}
						onClick={() => void startSimulation()}
						disabled={!state.circuit}
						title={t('simulateTitle', formatShortcut('Mod+Enter'))}
					>
						<Play size={14} /> <span className="seg-label">{t('simulateMode')}</span>
					</button>
				</div>
			</div>

			<div className="topbar-right">
				{project && (
					<span role="status" className="save-status-wrap">
						{state.saveStatus === 'failed' || state.saveStatus === 'unavailable' ? (
							<button
								type="button"
								className="save-status failed"
								onClick={exportOpen}
								title={
									state.saveStatus === 'unavailable'
										? t('storageUnavailable')
										: t(project.kind === 'library' ? 'saveFailedLibrary' : 'saveFailedProject', engine.saveErrorMessage ?? '')
								}
							>
								<AlertTriangle size={14} />
								<span className="save-label">{t(SAVE_LABELS.failed)}</span>
							</button>
						) : (
							<span className={`save-status ${state.saveStatus}`}>{t(SAVE_LABELS[state.saveStatus])}</span>
						)}
					</span>
				)}
				<MenuButton
					entries={() => exportMenuEntries(state)}
					className="btn btn-ghost topbar-export"
					plain
					title={t('exportTitle')}
					ariaLabel={t('export')}
					align="right"
					disabled={!project}
					returnFocusToCanvas
				>
					<Download size={15} />
					<span className="export-btn-label">{t('export')}</span>
					<ChevronDown size={13} className="export-btn-chevron" />
				</MenuButton>
				<button
					type="button"
					className="cmd-trigger"
					onClick={showCommandPalette}
					title={t('commandPaletteTitle', formatShortcut('Mod+K'))}
					aria-label={t('commandPalette')}
				>
					<Search size={14} />
					<span className="cmd-trigger-label">{t('commands')}</span>
					<kbd className="cmd-trigger-kbd">{formatShortcut('Mod+K')}</kbd>
				</button>
				<button
					type="button"
					className="icon-btn"
					disabled={!undo.enabled(state)}
					onClick={undo.run}
					title={t('undoTitle', state.undoLabel ?? '', formatShortcut('Mod+Z'))}
				>
					<Undo2 size={17} />
				</button>
				<button
					type="button"
					className="icon-btn"
					disabled={!redo.enabled(state)}
					onClick={redo.run}
					title={t('redoTitle', state.redoLabel ?? '', formatShortcut('Mod+Shift+Z'))}
				>
					<Redo2 size={17} />
				</button>
				<span className="topbar-divider" />
				<button type="button" className="icon-btn optional" onClick={onShowShortcuts} title={t('shortcutsTitle')}>
					<Keyboard size={17} />
				</button>
				<button type="button" className="icon-btn optional" onClick={onToggleTheme} title={dark ? t('lightTheme') : t('darkTheme')}>
					{dark ? <Sun size={17} /> : <Moon size={17} />}
				</button>
				<button type="button" className="icon-btn" onClick={onShowPreferences} title={t('preferencesTitle')}>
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
