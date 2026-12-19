import { memo, useCallback, useMemo, useRef, useState } from 'react'
import { ChevronRight, Library, Plus, Search, X } from 'lucide-react'
import { dragType, engine } from '../core/engine'
import type { EditorState, PaletteItem, PaletteNode, ProjectNode } from '../core/types'
import { Menu } from './Menu'
import { command, matches } from './commands'
import { LibrariesDialog } from './features/library/dialogs'
import { Thumbnail } from './Thumbnail'
import { useEngine, useStoredState } from './hooks'
import { startDragPreview } from './dragPreview'
import { paletteHelpEntries } from './features/help'
import { ProjectTree } from './features/library/ProjectTree'
import { componentAliases, isFrequentFolder, rankCommands } from './features/find/rank'
import { t } from '../i18n/en/canvas'

export type SidebarTab = 'components' | 'circuits'

export function Sidebar({
	state,
	tab,
	onTabChange,
	onClose,
	onItemOpen,
	onInlineCreateState,
}: {
	state: EditorState
	tab: SidebarTab
	onTabChange: (tab: SidebarTab) => void
	onClose?: () => void
	/** Called after an item was opened or a component added, e.g. to close the floating sidebar on phones. */
	onItemOpen?: () => void
	onInlineCreateState?: (state: 'start' | 'done') => void
}) {
	return (
		<aside className="sidebar" aria-label={t('sidebar')}>
			<div className="tabs" role="tablist">
				<button
					type="button"
					role="tab"
					aria-selected={tab === 'components'}
					className={tab === 'components' ? 'selected' : ''}
					onClick={() => onTabChange('components')}
				>
					{t('components')}
				</button>
				<button
					type="button"
					role="tab"
					aria-selected={tab === 'circuits'}
					className={tab === 'circuits' ? 'selected' : ''}
					onClick={() => onTabChange('circuits')}
				>
					{state.project?.kind === 'library' ? t('library') : t('project')}
				</button>
				{onClose && (
					<button type="button" className="icon-btn small panel-close" onClick={onClose} aria-label={t('closeSidebar')} title={t('closeSidebar')}>
						<X size={15} />
					</button>
				)}
			</div>
			{tab === 'components' ? (
				<Palette state={state} onPlaced={onItemOpen} />
			) : (
				<ProjectTree state={state} onItemOpen={onItemOpen} onInlineCreateState={onInlineCreateState} />
			)}
		</aside>
	)
}

/** ---- Palette */

function Palette({ state, onPlaced }: { state: EditorState; onPlaced?: () => void }) {
	const palette = useEngine(() => engine.palette)
	const items = useEngine(() => engine.items)
	const [query, setQuery] = useState('')
	const [collapsed, setCollapsed] = useStoredState<Record<string, boolean>>('antares.paletteCollapsed', {})
	const canPlace = !!state.circuit && !state.document && state.mode === 'edit' && state.editable && state.view === 'circuit'
	// Stable, so the memoized rows don't re-render
	const onPlacedRef = useRef(onPlaced)
	onPlacedRef.current = onPlaced
	const place = useCallback((key: string) => {
		engine.placeAtCenter(key)
		onPlacedRef.current?.()
	}, [])

	const [showLibraries, setShowLibraries] = useState(false)
	const circuitType = state.circuit?.type

	// Only components that fit the open circuit's type (digital or analog) are offered.
	// Libraries are top-level nodes; with a single library its folders are shown directly.
	const { roots, libraryRoots } = useMemo(() => {
		const fits = (nodes: PaletteNode[]): PaletteNode[] =>
			nodes.flatMap((n): PaletteNode[] => {
				if (n.kind !== 'folder') return !circuitType || n.type === circuitType ? [n] : []
				const children = fits(n.children)
				return children.length > 0 ? [{ ...n, children }] : []
			})
		const filtered = fits(palette)
		const [first] = filtered
		if (filtered.length === 1 && first.kind === 'folder') return { roots: first.children, libraryRoots: false }
		return { roots: filtered, libraryRoots: true }
	}, [palette, circuitType])

	// Everything that can be searched, with the matcher of the command search (English names, aliases, folders)
	const searchable = useMemo(() => {
		type Entry = PaletteItem & { folder: string; label: string; path: string; keywords?: string; aliases: string[]; enabled: true; searchOnly: true }
		const entry = (item: PaletteItem, folder: string, folderEn?: string): Entry => ({
			...item,
			folder,
			label: item.name,
			path: folder,
			keywords: folderEn,
			aliases: componentAliases(item.name, item.en),
			enabled: true,
			searchOnly: true,
		})
		const byKey = new Map<string, Entry>()
		// The project's own circuits, placeable as sub-circuits (except the open one), listed before library parts
		const own = (nodes: ProjectNode[]) =>
			nodes.forEach((n) => {
				if (n.kind === 'folder') own(n.children)
				else if (n.kind === 'circuit' && n.key && !n.isOpen && (!circuitType || n.type === circuitType)) {
					byKey.set(n.key, entry({ kind: 'circuit', key: n.key, name: n.name, type: n.type ?? '' }, t('thisProject')))
				}
			})
		own(items ?? [])
		// Each component once, under its group rather than "Frequently used"
		const walk = (nodes: PaletteNode[], folder: string, folderEn?: string) =>
			nodes.forEach((n) => {
				if (n.kind === 'folder') walk(n.children, n.name, n.en)
				else {
					const existing = byKey.get(n.key)
					if (!existing || (isFrequentFolder(existing.folder) && !isFrequentFolder(folder))) byKey.set(n.key, entry(n, folder, folderEn))
				}
			})
		walk(roots, '')
		return [...byKey.values()]
	}, [roots, items, circuitType])
	const results = useMemo(() => (query.trim() ? rankCommands(searchable, query) : null), [query, searchable])

	return (
		<div className="panel-scroll palette">
			<div className="search">
				<Search size={14} />
				<input
					value={query}
					onChange={(e) => setQuery(e.target.value)}
					placeholder={t('searchComponents')}
					aria-label={t('searchComponents')}
					onKeyDown={(e) => {
						// The search keeps the focus after placing a part: starting the simulation works from here too
						if (matches(e.nativeEvent, 'Mod+Enter')) {
							e.preventDefault()
							command('simulate').run()
							return
						}
						if (e.key === 'Escape') setQuery('')
						if (e.key === 'Enter' && results?.[0] && canPlace) place(results[0].key)
					}}
				/>
				{query && (
					<button type="button" className="icon-btn small" onClick={() => setQuery('')} aria-label={t('clearSearch')}>
						<X size={13} />
					</button>
				)}
			</div>
			{!state.project ? (
				<div className="hint">{t('openProjectToAdd')}</div>
			) : !canPlace && (
				<div className="hint">
					{!state.circuit || state.document
						? t('openCircuitToAdd')
						: state.mode === 'simulate'
						? t('stopSimulationToAdd')
						: state.view === 'symbol'
							? t('switchToCircuitToAdd')
							: t('cantEditHere')}
				</div>
			)}
			{results ? (
				results.length === 0 ? (
					<div className="empty-small">{t('noMatch', query)}</div>
				) : (
					<div className="palette-list">
						{results.map((item) => (
							<PaletteRow key={item.key} item={item} detail={item.folder} disabled={!canPlace} onPlace={place} />
						))}
					</div>
				)
			) : (
				<>
				{roots.map((node, i) =>
					node.kind === 'folder' ? (
						<PaletteFolder
							key={`${node.name}-${i}`}
							node={node}
							path={node.name}
							collapsed={collapsed}
							setCollapsed={setCollapsed}
							disabled={!canPlace}
							onPlace={place}
							depth={0}
							defaultOpen={libraryRoots}
						/>
					) : (
						<PaletteRow key={node.key} item={node} disabled={!canPlace} onPlace={place} />
					),
				)}
				{state.project && roots.length === 0 && (
					<div className="empty-small">
						{circuitType?.toLowerCase() === 'digital'
							? t('noComponentsDigital')
							: circuitType?.toLowerCase() === 'analog'
								? t('noComponentsAnalog')
								: t('noComponents')}
					</div>
				)}
				</>
			)}
			{state.project && (
				<div className="palette-footer">
					<button type="button" className="link-btn" onClick={() => setShowLibraries(true)}>
						<Library size={14} /> {t('componentLibraries')}
					</button>
				</div>
			)}
			{showLibraries && <LibrariesDialog onClose={() => setShowLibraries(false)} />}
		</div>
	)
}

function PaletteFolder({
	node,
	path,
	collapsed,
	setCollapsed,
	disabled,
	onPlace,
	depth,
	defaultOpen = false,
}: {
	defaultOpen?: boolean
	onPlace: (key: string) => void
	node: Extract<PaletteNode, { kind: 'folder' }>
	path: string
	collapsed: Record<string, boolean>
	setCollapsed: (v: Record<string, boolean>) => void
	disabled: boolean
	depth: number
}) {
	// Library roots (shown when several libraries are used) and "Frequently used" start expanded
	const isCollapsed = collapsed[path] ?? !(defaultOpen || isFrequentFolder(path))
	return (
		<section className={`palette-folder depth-${depth}`}>
			<button
				type="button"
				className="folder-header"
				aria-expanded={!isCollapsed}
				onClick={() => setCollapsed({ ...collapsed, [path]: !isCollapsed })}
			>
				<ChevronRight size={14} className={`chevron${isCollapsed ? '' : ' open'}`} />
				<span>{node.name}</span>
				<span className="count">{countItems(node.children)}</span>
			</button>
			{!isCollapsed && (
				<div className="palette-list">
					{node.children.map((child, i) =>
						child.kind === 'folder' ? (
							<PaletteFolder
								key={`${child.name}-${i}`}
								node={child}
								path={`${path}/${child.name}`}
								collapsed={collapsed}
								setCollapsed={setCollapsed}
								disabled={disabled}
								onPlace={onPlace}
								depth={depth + 1}
							/>
						) : (
							<PaletteRow key={child.key} item={child} disabled={disabled} onPlace={onPlace} />
						),
					)}
				</div>
			)}
		</section>
	)
}

/** Whether a palette folder (name or path) is "Frequently used", in the library's English or German name. */
const countItems = (nodes: PaletteNode[]): number =>
	nodes.reduce((n, c) => n + (c.kind === 'folder' ? countItems(c.children) : 1), 0)

const PaletteRow = memo(function PaletteRow({
	item,
	detail,
	disabled,
	onPlace,
}: {
	item: PaletteItem
	detail?: string
	disabled: boolean
	onPlace: (key: string) => void
}) {
	const [menu, setMenu] = useState<{ x: number; y: number } | null>(null)
	return (
		<>
			<button
				type="button"
				className="palette-item"
				draggable={!disabled}
				aria-disabled={disabled}
				// Out of the Tab order while nothing can be placed (e.g. a document is open), so the editor is reached sooner
				tabIndex={disabled ? -1 : undefined}
				title={disabled ? item.name : t('clickOrDrag', item.name)}
				onClick={() => !disabled && onPlace(item.key)}
				onContextMenu={(e) => {
					e.preventDefault()
					setMenu({ x: e.clientX, y: e.clientY })
				}}
				onDragStart={(e) => {
					e.dataTransfer.setData(dragType(item.key), '1')
					e.dataTransfer.setData('text/plain', item.name)
					e.dataTransfer.effectAllowed = 'copy'
					startDragPreview(
						e,
						<>
							<Thumbnail itemKey={item.key} kind={item.kind} />
							<span>{item.name}</span>
						</>,
					)
				}}
			>
				<Thumbnail itemKey={item.key} kind={item.kind} />
				{detail ? (
					// Search results: the full name (similar names differ at the end) above the folder
					<span className="item-text">
						<span className="item-name">{item.name}</span>
						<span className="item-detail truncate">{detail}</span>
					</span>
				) : (
					<span className="item-name truncate">{item.name}</span>
				)}
			</button>
			{menu && (
				<Menu
					entries={[
						{ label: t('addToCircuit'), icon: <Plus size={15} />, disabled, onSelect: () => onPlace(item.key) },
						'separator',
						...paletteHelpEntries(item.key),
					]}
					x={menu.x}
					y={menu.y}
					onClose={() => setMenu(null)}
				/>
			)}
		</>
	)
})

/** ---- Items of the project: see `features/library/ProjectTree.tsx` */
