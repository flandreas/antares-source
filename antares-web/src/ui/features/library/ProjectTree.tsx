import { useEffect, useMemo, useRef, useState, type DragEvent, type KeyboardEvent, type MouseEvent, type ReactNode } from 'react'
import {
	BookMarked,
	ChevronDown,
	ChevronRight,
	ChevronsDownUp,
	ChevronsUpDown,
	Copy,
	Cpu,
	Folder,
	FolderOpen,
	FolderPlus,
	History,
	Image as ImageIcon,
	Library as LibraryIcon,
	MemoryStick,
	MoreHorizontal,
	Pencil,
	Plus,
	Search,
	Settings2,
	Sigma,
	Star,
	Table2,
	Trash2,
	Waves,
	Workflow,
	X,
} from 'lucide-react'
import { dragType, engine } from '../../../core/engine'
import type { EditorState, ItemKind } from '../../../core/types'
import { Menu, MenuButton, type MenuEntry } from '../../Menu'
import { LibrariesDialog } from '../../Libraries'
import { useStoredState } from '../../hooks'
import { deleteItem, itemNames } from '../../projectActions'
import { newItemActions } from '../registry'
import { showDeletedCircuits, showHistory } from '../history'
import { libraryApi, useLibraryTree, type Tree, type TreeFolder, type TreeItem, type TreeNode } from './api'
import { closeLibrary, deleteFolder, folderProperties, newItemIn } from './actions'
import { showProperties } from './PropertiesDialog'
import { showLibraryManager } from './LibraryManager'
import { startDragPreview } from '../../dragPreview'

const itemIcons: Record<ItemKind, ReactNode> = {
	circuit: <Cpu size={15} />,
	truthTable: <Table2 size={15} />,
	fsm: <Workflow size={15} />,
	memory: <MemoryStick size={15} />,
	expression: <Sigma size={15} />,
	image: <ImageIcon size={15} />,
}

/** HTML drag data type for moving tree nodes; its value is the node's path. Not matched by the canvas drop target. */
const TREE_DRAG_TYPE = 'application/x-antares.tree'

type DropPosition = 'before' | 'after' | 'inside'

interface DropTarget {
	path: string
	position: DropPosition
}

type InlineEdit =
	| { kind: 'item'; uuid: string; itemKind: ItemKind; initialName: string; isNew?: boolean }
	| { kind: 'folder'; path: string; parentPath: string; initialName: string; isNew?: boolean }

const parentOf = (path: string) => (path.includes('.') ? path.slice(0, path.lastIndexOf('.')) : '')
const indexOf = (path: string) => Number(path.slice(path.lastIndexOf('.') + 1))

function uniqueName(base: string, existing: string[]): string {
	if (!existing.includes(base)) return base
	let i = 2
	while (existing.includes(`${base} ${i}`)) i++
	return `${base} ${i}`
}

/** Folder and index a node dropped at [target] is moved to. */
function destination(target: DropTarget): { folder: string; index: number } {
	if (target.position === 'inside') return { folder: target.path, index: -1 }
	return { folder: parentOf(target.path), index: indexOf(target.path) + (target.position === 'after' ? 1 : 0) }
}

const countCircuits = (nodes: TreeNode[]): number =>
	nodes.reduce((n, c) => n + (c.kind === 'folder' ? countCircuits(c.children) : c.kind === 'circuit' ? 1 : 0), 0)

const folderKeys = (nodes: TreeNode[], prefix: string, into: string[] = []): string[] => {
	nodes.forEach((n) => {
		if (n.kind !== 'folder') return
		const key = `${prefix}/${n.name}`
		into.push(key)
		folderKeys(n.children, key, into)
	})
	return into
}

/** Finds the collapsed-state keys of all ancestor folders containing item [uuid] or folder [folderPath]. */
function ancestorKeys(
	nodes: TreeNode[],
	prefix: string,
	target: { uuid?: string; folderPath?: string },
	trail: string[] = [],
): string[] | null {
	for (const n of nodes) {
		if (n.kind === 'folder') {
			const key = `${prefix}/${n.name}`
			if (target.folderPath !== undefined && n.path === target.folderPath) return [...trail, key]
			const found = ancestorKeys(n.children, key, target, [...trail, key])
			if (found) return found
		} else if (target.uuid !== undefined && n.uuid === target.uuid) {
			return trail
		}
	}
	return null
}

/** Direct child folder names under [parentPath] ("" for root). */
function siblingFolderNames(nodes: TreeNode[], parentPath: string): string[] {
	let current: TreeNode[] | undefined = nodes
	if (parentPath !== '') {
		for (const idx of parentPath.split('.')) {
			const node: TreeNode | undefined = current?.[Number(idx)]
			current = node?.kind === 'folder' ? node.children : undefined
		}
	}
	return (current ?? []).filter((n): n is TreeFolder => n.kind === 'folder').map((n) => n.name)
}

/** Filters tree nodes by case-insensitive substring match, keeping ancestor folders of matching items. */
function filterTree(nodes: TreeNode[], query: string): TreeNode[] {
	const result: TreeNode[] = []
	for (const node of nodes) {
		if (node.kind === 'folder') {
			if (node.name.toLowerCase().includes(query)) {
				result.push(node)
			} else {
				const children = filterTree(node.children, query)
				if (children.length > 0) result.push({ ...node, children })
			}
		} else if (node.name.toLowerCase().includes(query)) {
			result.push(node)
		}
	}
	return result
}

/**
 * The tree of the open project or library (desktop: `LibraryTreeViewSwing` with `DigitalLibraryTreeViewActionsSwing`):
 * folders that can be collapsed, created, renamed and deleted, items and folders that can be moved by drag and drop,
 * and circuits that can be dragged onto the canvas to use them as sub-circuits.
 */
export function ProjectTree({
	state,
	onItemOpen,
	onInlineCreateState,
}: {
	state: EditorState
	onItemOpen?: () => void
	/** Reports when an inline circuit creation edit starts or finishes so the sidebar stays on Project while naming. */
	onInlineCreateState?: (state: 'start' | 'done') => void
}) {
	const tree = useLibraryTree()
	const editing = state.mode === 'edit'
	const [collapsed, setCollapsed] = useStoredState<Record<string, boolean>>('antares.treeCollapsed', {})
	const [menu, setMenu] = useState<{ x: number; y: number; entries: MenuEntry[]; trigger: HTMLElement | null } | null>(null)
	const [drop, setDrop] = useState<DropTarget | null>(null)
	const [showLibraries, setShowLibraries] = useState(false)
	const [filter, setFilter] = useState('')
	const [inlineEdit, setInlineEdit] = useState<InlineEdit | null>(null)
	const [editDraft, setEditDraft] = useState('')
	const scrollRef = useRef<HTMLDivElement>(null)
	const treeRef = useRef<HTMLDivElement>(null)
	const inlineInputRef = useRef<HTMLInputElement>(null)
	const cancelEditRef = useRef(false)
	const dragged = useRef<string | null>(null)
	/** Whether the dragged node can move into a folder, by "source>folder"; null while being asked */
	const allowed = useRef(new Map<string, boolean | null>())
	const expandTimer = useRef<{ key: string; timer: number } | null>(null)
	const lastProjectUuid = useRef<string | null>(null)
	const lastScrolledActive = useRef<string | null>(null)

	const activeUuid = state.circuit?.uuid ?? state.document?.uuid ?? null
	const filterQuery = filter.trim().toLowerCase()
	const isFiltering = filterQuery.length > 0

	// Reset scroll position and filter when switching projects
	useEffect(() => {
		const uuid = tree?.uuid ?? null
		if (uuid !== lastProjectUuid.current) {
			lastProjectUuid.current = uuid
			lastScrolledActive.current = null
			setFilter('')
			setInlineEdit(null)
			if (scrollRef.current) scrollRef.current.scrollTop = 0
		}
	}, [tree?.uuid])

	// Expand ancestors and scroll the active circuit/document into view when it changes
	useEffect(() => {
		if (!tree || !activeUuid) return
		const scrollKey = `${tree.uuid}:${activeUuid}`
		if (lastScrolledActive.current === scrollKey) return
		lastScrolledActive.current = scrollKey
		const ancestors = ancestorKeys(tree.children, tree.uuid, { uuid: activeUuid })
		if (ancestors && ancestors.some((k) => collapsed[k])) {
			const next = { ...collapsed }
			ancestors.forEach((k) => delete next[k])
			setCollapsed(next)
		}
		requestAnimationFrame(() => {
			scrollRef.current?.querySelector<HTMLElement>(`[data-tree-uuid="${CSS.escape(activeUuid)}"]`)?.scrollIntoView({ block: 'nearest' })
		})
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [tree?.uuid, activeUuid])

	// Focus, select, and scroll the inline name input into view when started
	useEffect(() => {
		if (!inlineEdit) return
		requestAnimationFrame(() => {
			const input = inlineInputRef.current
			if (!input) return
			input.scrollIntoView({ block: 'nearest' })
			input.focus({ preventScroll: true })
			input.select()
		})
	}, [inlineEdit])

	const visibleNodes = useMemo(() => {
		if (!tree) return []
		return isFiltering ? filterTree(tree.children, filterQuery) : tree.children
	}, [tree, isFiltering, filterQuery])

	if (tree === undefined) return null
	if (!tree) return <div className="empty-small">Open a project to see its circuits.</div>

	const isLibrary = tree.kind === 'library'
	const rootKey = tree.uuid
	const circuitCount = countCircuits(tree.children)
	const allFolders = folderKeys(tree.children, rootKey)
	const anyExpanded = allFolders.some((k) => !collapsed[k])

	const setAll = (value: boolean) => {
		const next = { ...collapsed }
		allFolders.forEach((k) => {
			if (value) next[k] = true
			else delete next[k]
		})
		setCollapsed(next)
	}

	const expandFolderPath = (folderPath: string) => {
		if (!folderPath) return
		const ancestors = ancestorKeys(tree.children, rootKey, { folderPath })
		if (ancestors && ancestors.some((k) => collapsed[k])) {
			const next = { ...collapsed }
			ancestors.forEach((k) => delete next[k])
			setCollapsed(next)
		}
	}

	/** Creates a circuit immediately and opens an inline name input in the tree. */
	const createCircuitInline = async (folder: string, type: 'digital' | 'analog') => {
		if (!editing) return
		const defaultName = uniqueName(type === 'analog' ? 'Analog circuit' : 'Circuit', itemNames('circuit'))
		onInlineCreateState?.('start')
		const uuid = await libraryApi.createCircuit(defaultName, type, folder)
		if (!uuid) {
			onInlineCreateState?.('done')
			return
		}
		setFilter('')
		expandFolderPath(folder)
		cancelEditRef.current = false
		setEditDraft(defaultName)
		setInlineEdit({ kind: 'item', uuid, itemKind: 'circuit', initialName: defaultName, isNew: true })
	}

	/** Creates a folder immediately and opens an inline name input in the tree. */
	const createFolderInline = async (parent: string) => {
		if (!editing) return
		const names = siblingFolderNames(tree.children, parent)
		const defaultName = uniqueName('New folder', names)
		const newPath = await libraryApi.addFolder(parent, defaultName)
		if (!newPath) return
		setFilter('')
		expandFolderPath(parent)
		cancelEditRef.current = false
		setEditDraft(defaultName)
		setInlineEdit({ kind: 'folder', path: newPath, parentPath: parent, initialName: defaultName, isNew: true })
	}

	const startRenameItem = (item: TreeItem) => {
		if (!editing) return
		cancelEditRef.current = false
		setEditDraft(item.name)
		setInlineEdit({ kind: 'item', uuid: item.uuid, itemKind: item.kind, initialName: item.name })
	}

	const startRenameFolder = (folder: TreeFolder) => {
		if (!editing) return
		cancelEditRef.current = false
		setEditDraft(folder.name)
		setInlineEdit({ kind: 'folder', path: folder.path, parentPath: parentOf(folder.path), initialName: folder.name })
	}

	const finishInlineEdit = async (cancel: boolean) => {
		const target = inlineEdit
		if (!target) return
		setInlineEdit(null)
		const restoreRowFocus = () => {
			requestAnimationFrame(() => {
				const selector =
					target.kind === 'item'
						? `[data-tree-uuid="${CSS.escape(target.uuid)}"] .circuit-open`
						: `[data-tree-path="${CSS.escape(target.path)}"] .tree-open`
				treeRef.current?.querySelector<HTMLElement>(selector)?.focus({ preventScroll: true })
			})
		}

		if (cancel || cancelEditRef.current) {
			cancelEditRef.current = false
			if (target.isNew && target.kind === 'item') onInlineCreateState?.('done')
			else restoreRowFocus()
			return
		}

		const trimmed = editDraft.trim()
		if (trimmed && trimmed !== target.initialName) {
			if (target.kind === 'item') {
				const others = itemNames(target.itemKind).filter((n) => n !== target.initialName)
				if (others.includes(trimmed)) {
					engine.message('warning', 'Rename', 'An item with this name already exists.')
				} else {
					engine.renameItem(target.uuid, trimmed)
				}
			} else {
				const others = siblingFolderNames(tree.children, target.parentPath).filter((n) => n !== target.initialName)
				if (others.includes(trimmed)) {
					engine.message('warning', 'Rename folder', 'A folder with this name already exists here.')
				} else {
					const info = await libraryApi.folder(target.path)
					await libraryApi.renameFolder(target.path, { ...(info?.name ?? {}), en: trimmed })
				}
			}
		}

		if (target.isNew && target.kind === 'item') {
			onInlineCreateState?.('done')
		}
	}

	const newEntries = (folder: string): MenuEntry[] => [
		{ label: 'Circuit', icon: <Cpu size={15} />, disabled: !editing, onSelect: () => void createCircuitInline(folder, 'digital') },
		{ label: 'Analog circuit', icon: <Waves size={15} />, disabled: !editing, onSelect: () => void createCircuitInline(folder, 'analog') },
		{ label: 'Folder', icon: <FolderPlus size={15} />, disabled: !editing, onSelect: () => void createFolderInline(folder) },
		...(newItemActions.length > 0 ? (['separator'] as MenuEntry[]) : []),
		...newItemActions.map(
			(a): MenuEntry => ({ label: a.label, icon: a.icon, disabled: !editing, onSelect: () => void newItemIn(folder, a.run) }),
		),
	]

	/** The "…" menu; new items are in the New button's menu. */
	const moreMenu = (): MenuEntry[] => [
		{ label: 'Expand all', icon: <ChevronsUpDown size={15} />, onSelect: () => setAll(false) },
		{ label: 'Collapse all', icon: <ChevronsDownUp size={15} />, onSelect: () => setAll(true) },
		'separator',
		{ label: 'Deleted circuits…', icon: <History size={15} />, onSelect: () => void showDeletedCircuits() },
		'separator',
		{ label: 'Component libraries…', icon: <LibraryIcon size={15} />, onSelect: () => setShowLibraries(true) },
		{ label: isLibrary ? 'Library properties…' : 'Project properties…', icon: <Settings2 size={15} />, onSelect: () => void showProperties() },
		...(isLibrary ? ([{ label: 'Close library', icon: <X size={15} />, onSelect: () => void closeLibrary() }] as MenuEntry[]) : []),
	]

	const rootMenu = (): MenuEntry[] => [{ heading: 'New' }, ...newEntries(''), 'separator', ...moreMenu()]

	const folderMenu = (folder: TreeFolder, key: string): MenuEntry[] => {
		const isCollapsed = !!collapsed[key]
		return [
			{ heading: 'New in this folder' },
			...newEntries(folder.path),
			'separator',
			{
				label: isCollapsed ? 'Expand' : 'Collapse',
				icon: isCollapsed ? <ChevronsUpDown size={15} /> : <ChevronsDownUp size={15} />,
				onSelect: () => setCollapsed({ ...collapsed, [key]: !isCollapsed }),
			},
			{ label: 'Rename', icon: <Pencil size={15} />, disabled: !editing, onSelect: () => startRenameFolder(folder) },
			{ label: 'Properties…', icon: <Settings2 size={15} />, onSelect: () => void folderProperties(folder.path, editing) },
			'separator',
			{
				label: folder.children.length > 0 ? 'Delete (folder not empty)' : 'Delete…',
				icon: <Trash2 size={15} />,
				danger: true,
				disabled: !editing || folder.children.length > 0,
				onSelect: () => void deleteFolder(folder.path, folder.name),
			},
		]
	}

	const itemMenu = (item: TreeItem): MenuEntry[] => [
		{
			label: 'Open',
			icon: <FolderOpen size={15} />,
			disabled: item.isOpen,
			onSelect: () => {
				engine.openItem(item.uuid)
				onItemOpen?.()
			},
		},
		{ label: 'Rename', icon: <Pencil size={15} />, disabled: !editing, onSelect: () => startRenameItem(item) },
		...(item.kind === 'circuit'
			? ([
					{ label: 'Duplicate', icon: <Copy size={15} />, disabled: !editing, onSelect: () => engine.duplicateCircuit(item.uuid) },
					{ label: 'Version history…', icon: <History size={15} />, onSelect: () => void showHistory(item.uuid, item.name) },
					{
						label: isLibrary ? 'Open first when editing' : 'Open on project start',
						icon: <Star size={15} />,
						checked: item.isDefault,
						disabled: item.isDefault,
						onSelect: () => engine.setDefaultCircuit(item.uuid),
					},
				] as MenuEntry[])
			: []),
		'separator',
		{
			label: 'Delete…',
			icon: <Trash2 size={15} />,
			danger: true,
			disabled: !editing || (!isLibrary && item.kind === 'circuit' && item.isOpen && circuitCount <= 1),
			onSelect: () => void deleteItem(item),
		},
	]

	const openMenu = (e: MouseEvent, entries: MenuEntry[]) => {
		e.preventDefault()
		e.stopPropagation()
		const trigger = (e.currentTarget as HTMLElement).querySelector<HTMLElement>('.tree-open, .circuit-open') ?? (e.currentTarget as HTMLElement)
		setMenu({ x: e.clientX, y: e.clientY, entries, trigger })
	}

	/** ---- Keyboard navigation on the tree */

	const onTreeKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
		if (inlineEdit || !treeRef.current) return
		const buttons = [...treeRef.current.querySelectorAll<HTMLButtonElement>('.tree-open, .circuit-open')]
		const activeEl = document.activeElement as HTMLElement | null
		const currentRow = activeEl?.closest<HTMLElement>('[role="treeitem"]')
		const currentBtn = currentRow?.querySelector<HTMLButtonElement>('.tree-open, .circuit-open') ?? null
		const idx = currentBtn ? buttons.indexOf(currentBtn) : -1
		if (idx < 0) return

		if (e.key === 'ArrowDown') {
			e.preventDefault()
			buttons[Math.min(buttons.length - 1, idx + 1)]?.focus({ preventScroll: true })
		} else if (e.key === 'ArrowUp') {
			e.preventDefault()
			buttons[Math.max(0, idx - 1)]?.focus({ preventScroll: true })
		} else if (e.key === 'Home') {
			e.preventDefault()
			buttons[0]?.focus({ preventScroll: true })
		} else if (e.key === 'End') {
			e.preventDefault()
			buttons[buttons.length - 1]?.focus({ preventScroll: true })
		} else if (e.key === 'ArrowRight' && currentRow?.classList.contains('tree-folder-row')) {
			e.preventDefault()
			const folderKey = currentRow.dataset.folderKey
			if (folderKey && collapsed[folderKey]) setCollapsed({ ...collapsed, [folderKey]: false })
			else buttons[idx + 1]?.focus({ preventScroll: true })
		} else if (e.key === 'ArrowLeft') {
			e.preventDefault()
			const folderKey = currentRow?.dataset.folderKey
			if (folderKey && !collapsed[folderKey] && currentRow?.classList.contains('tree-folder-row')) {
				setCollapsed({ ...collapsed, [folderKey]: true })
			} else {
				const parentFolder = currentRow?.closest('[role="group"]')?.parentElement?.querySelector<HTMLButtonElement>(':scope > .tree-folder-row .tree-open')
				parentFolder?.focus({ preventScroll: true })
			}
		}
	}

	/** ---- Drag and drop (desktop: `LibraryTreeViewTransferHandler`) */

	const canDrop = (target: DropTarget): boolean => {
		const source = dragged.current
		if (source === null || isFiltering) return false
		const { folder } = destination(target)
		const cacheKey = `${source}>${folder}`
		const ok = allowed.current.get(cacheKey)
		if (ok === undefined) {
			// Accepts until the engine answered, so quick drops work; the engine checks again when dropped
			allowed.current.set(cacheKey, null)
			void libraryApi.canMove(source, folder).then((yes) => dragged.current === source && allowed.current.set(cacheKey, yes))
		}
		return ok ?? true
	}

	const startDrag = (e: DragEvent, path: string, key: string | null, name = '') => {
		if (inlineEdit || isFiltering) {
			e.preventDefault()
			return
		}
		dragged.current = path
		allowed.current.clear()
		e.dataTransfer.setData(TREE_DRAG_TYPE, path)
		// Circuits can also be dropped onto the canvas as sub-circuits, where the editor shows them itself
		if (key) {
			e.dataTransfer.setData(dragType(key), '1')
			startDragPreview(e, <span>{name}</span>)
		}
		e.dataTransfer.effectAllowed = key ? 'copyMove' : 'move'
	}

	const endDrag = () => {
		dragged.current = null
		setDrop(null)
		if (expandTimer.current) window.clearTimeout(expandTimer.current.timer)
		expandTimer.current = null
	}

	const dragOver = (e: DragEvent, node: TreeNode, key: string | null) => {
		if (dragged.current === null || isFiltering || !e.dataTransfer.types.includes(TREE_DRAG_TYPE)) return
		e.stopPropagation()
		const rect = (e.currentTarget as HTMLElement).getBoundingClientRect()
		const y = (e.clientY - rect.top) / rect.height
		// Folders accept drops inside; their top and (when closed or empty) bottom edges insert next to them
		let position: DropPosition
		if (node.kind !== 'folder') position = y < 0.5 ? 'before' : 'after'
		else if (y < 0.25) position = 'before'
		else if (y > 0.75 && ((key && collapsed[key]) || node.children.length === 0)) position = 'after'
		else position = 'inside'
		const target = { path: node.path, position }
		if (target.path === dragged.current || target.path.startsWith(`${dragged.current}.`) || !canDrop(target)) {
			if (drop) setDrop(null)
			return
		}
		e.preventDefault()
		e.dataTransfer.dropEffect = 'move'
		if (drop?.path !== target.path || drop.position !== target.position) setDrop(target)
		// Hovering over a collapsed folder opens it
		if (node.kind === 'folder' && key && collapsed[key] && position === 'inside') {
			if (expandTimer.current?.key !== key) {
				if (expandTimer.current) window.clearTimeout(expandTimer.current.timer)
				expandTimer.current = { key, timer: window.setTimeout(() => setCollapsed({ ...collapsed, [key]: false }), 600) }
			}
		} else if (expandTimer.current) {
			window.clearTimeout(expandTimer.current.timer)
			expandTimer.current = null
		}
	}

	const dropOn = (e: DragEvent) => {
		const source = dragged.current
		const target = drop
		endDrag()
		if (source === null || !target) return
		e.preventDefault()
		e.stopPropagation()
		const { folder, index } = destination(target)
		void libraryApi.move(source, folder, index).then((moved) => moved || engine.message('error', '', "This can't be moved there."))
	}

	const rootDragOver = (e: DragEvent) => {
		if (dragged.current === null || isFiltering || !e.dataTransfer.types.includes(TREE_DRAG_TYPE)) return
		const target: DropTarget = { path: '', position: 'inside' }
		if (!canDrop(target)) return
		e.preventDefault()
		e.dataTransfer.dropEffect = 'move'
		if (drop?.path !== '' || drop.position !== 'inside') setDrop(target)
	}

	const dropClass = (path: string) => (drop?.path === path ? ` drop-${drop.position}` : '')

	const renderInlineInput = (ariaLabel: string) => (
		<input
			ref={inlineInputRef}
			className="input tree-inline-input"
			aria-label={ariaLabel}
			data-tree-editing="true"
			value={editDraft}
			onChange={(e) => setEditDraft(e.target.value)}
			onClick={(e) => e.stopPropagation()}
			onDoubleClick={(e) => e.stopPropagation()}
			onBlur={() => void finishInlineEdit(false)}
			onKeyDown={(e) => {
				e.stopPropagation()
				if (e.key === 'Enter') {
					e.preventDefault()
					e.currentTarget.blur()
				} else if (e.key === 'Escape') {
					e.preventDefault()
					cancelEditRef.current = true
					void finishInlineEdit(true)
				}
			}}
		/>
	)

	/** ---- Rendering */

	const renderNodes = (nodes: TreeNode[], depth: number, prefix: string): ReactNode =>
		nodes.map((node) => {
			if (node.kind === 'folder') {
				const key = `${prefix}/${node.name}`
				const isCollapsed = isFiltering ? false : !!collapsed[key]
				const isEditingThis = inlineEdit?.kind === 'folder' && inlineEdit.path === node.path
				return (
					<div key={`folder-${node.path}`} className="tree-folder">
						<div
							role="treeitem"
							aria-expanded={!isCollapsed}
							aria-selected={false}
							aria-level={depth + 1}
							data-tree-path={node.path}
							data-folder-key={key}
							className={`tree-row tree-folder-row${dropClass(node.path)}`}
							style={{ paddingLeft: 4 + depth * 14 }}
							draggable={editing && !isEditingThis && !isFiltering}
							onDragStart={(e) => startDrag(e, node.path, null)}
							onDragEnd={endDrag}
							onDragOver={(e) => dragOver(e, node, key)}
							onDragLeave={(e) => {
								if (!(e.currentTarget as HTMLElement).contains(e.relatedTarget as Node)) setDrop(null)
							}}
							onDrop={dropOn}
							onContextMenu={(e) => openMenu(e, folderMenu(node, key))}
							onKeyDown={(e) => {
								if (e.key === 'F2' && editing && !isEditingThis) {
									e.preventDefault()
									e.stopPropagation()
									startRenameFolder(node)
								}
							}}
						>
							{isEditingThis ? (
								<div className="tree-open tree-editing-row">
									<ChevronRight size={13} className={`chevron${isCollapsed ? '' : ' open'}`} />
									<span className="tree-icon folder-icon">{isCollapsed ? <Folder size={15} /> : <FolderOpen size={15} />}</span>
									{renderInlineInput('Folder name')}
								</div>
							) : (
								<>
									<button
										type="button"
										className="tree-open"
										aria-expanded={!isCollapsed}
										onClick={() => setCollapsed({ ...collapsed, [key]: !isCollapsed })}
										onDoubleClick={() => editing && startRenameFolder(node)}
										title={node.name}
									>
										<ChevronRight size={13} className={`chevron${isCollapsed ? '' : ' open'}`} />
										<span className="tree-icon folder-icon">{isCollapsed ? <Folder size={15} /> : <FolderOpen size={15} />}</span>
										<span className="truncate">{node.name}</span>
										{isCollapsed && node.children.length > 0 && <span className="tree-count">{node.children.length}</span>}
									</button>
									<MenuButton
										entries={() => folderMenu(node, key)}
										className="icon-btn small row-menu"
										title="Folder actions"
										ariaLabel={`Actions for folder ${node.name}`}
										align="right"
									>
										<MoreHorizontal size={15} />
									</MenuButton>
								</>
							)}
						</div>
						{!isCollapsed && (
							<div role="group">
								{renderNodes(node.children, depth + 1, key)}
								{node.children.length === 0 && (
									<div className="tree-empty" style={{ paddingLeft: 26 + (depth + 1) * 14 }}>
										Empty folder
									</div>
								)}
							</div>
						)}
					</div>
				)
			}
			const canvasKey = node.key !== null && !node.isOpen ? node.key : null
			const isEditingThis = inlineEdit?.kind === 'item' && inlineEdit.uuid === node.uuid
			return (
				<div
					key={node.uuid}
					role="treeitem"
					aria-selected={node.isOpen}
					aria-current={node.isOpen ? 'page' : undefined}
					aria-level={depth + 1}
					data-tree-uuid={node.uuid}
					className={`tree-row circuit-item${node.isOpen ? ' open' : ''}${dropClass(node.path)}`}
					style={{ paddingLeft: 4 + depth * 14 + 17 }}
					draggable={editing && !isEditingThis && !isFiltering}
					onDragStart={(e) => startDrag(e, node.path, canvasKey, node.name)}
					onDragEnd={endDrag}
					onDragOver={(e) => dragOver(e, node, null)}
					onDragLeave={(e) => {
						if (!(e.currentTarget as HTMLElement).contains(e.relatedTarget as Node)) setDrop(null)
					}}
					onDrop={dropOn}
					onContextMenu={(e) => openMenu(e, itemMenu(node))}
					onKeyDown={(e) => {
						if (e.key === 'F2' && editing && !isEditingThis) {
							e.preventDefault()
							e.stopPropagation()
							startRenameItem(node)
						}
					}}
				>
					{isEditingThis ? (
						<div className="circuit-open tree-editing-row">
							<span className="circuit-icon">
								{node.kind === 'circuit' && node.type === 'Analog' ? <Waves size={15} /> : itemIcons[node.kind]}
							</span>
							{renderInlineInput('Item name')}
						</div>
					) : (
						<>
							<button
								type="button"
								className="circuit-open"
								// Opening another item while simulating stops the simulation, as the row menu's Open does
								onClick={() => {
									engine.openItem(node.uuid)
									onItemOpen?.()
								}}
								onDoubleClick={(e) => {
									e.stopPropagation()
									if (editing) startRenameItem(node)
								}}
								title={
									node.isOpen
										? `${node.name} · double-click or press F2 to rename`
										: node.kind === 'circuit'
											? `Open “${node.name}” — or drag it onto a circuit to use it as a sub-circuit`
											: `Open “${node.name}”`
								}
							>
								<span className="circuit-icon">
									{node.kind === 'circuit' && node.type === 'Analog' ? <Waves size={15} /> : itemIcons[node.kind]}
								</span>
								<span className="truncate">{node.name}</span>
								{node.isDefault && <Star size={12} className="default-star" aria-label="Opens on start" />}
							</button>
							<MenuButton
								entries={() => itemMenu(node)}
								className="icon-btn small row-menu"
								title="More"
								ariaLabel={`More actions for ${node.name}`}
								align="right"
							>
								<MoreHorizontal size={15} />
							</MenuButton>
						</>
					)}
				</div>
			)
		})

	return (
		<div className="circuits project-tree">
			<div className="tree-toolbar">
				{isLibrary && <LibraryBanner tree={tree} />}
				<div className="panel-actions">
					<div className="split-btn">
						<button type="button" className="btn btn-sm" disabled={!editing} onClick={() => void createCircuitInline('', 'digital')}>
							<Plus size={14} /> New circuit
						</button>
						<MenuButton
							className="btn btn-sm split-btn-menu"
							title="New analog circuit, folder, truth table, state machine…"
							ariaLabel="New item options"
							disabled={!editing}
							entries={() => newEntries('')}
						>
							<ChevronDown size={14} />
						</MenuButton>
					</div>
					<div className="panel-actions-group">
						<button type="button" className="icon-btn" title="New folder" aria-label="New folder" disabled={!editing} onClick={() => void createFolderInline('')}>
							<FolderPlus size={16} />
						</button>
						<button
							type="button"
							className="icon-btn"
							title={anyExpanded ? 'Collapse all folders' : 'Expand all folders'}
							aria-label={anyExpanded ? 'Collapse all folders' : 'Expand all folders'}
							disabled={allFolders.length === 0}
							onClick={() => setAll(anyExpanded)}
						>
							{anyExpanded ? <ChevronsDownUp size={16} /> : <ChevronsUpDown size={16} />}
						</button>
						<MenuButton
							className="icon-btn"
							title={isLibrary ? 'More library actions' : 'More project actions'}
							ariaLabel={isLibrary ? 'More library actions' : 'More project actions'}
							align="right"
							entries={moreMenu}
						>
							<MoreHorizontal size={16} />
						</MenuButton>
					</div>
				</div>
				{tree.children.length > 0 && (
					<div className="search tree-filter">
						<Search size={14} />
						<input
							value={filter}
							onChange={(e) => setFilter(e.target.value)}
							placeholder="Filter items"
							aria-label="Filter project items"
							onKeyDown={(e) => {
								if (e.key === 'Escape') setFilter('')
							}}
						/>
						{filter && (
							<button type="button" className="icon-btn small" onClick={() => setFilter('')} aria-label="Clear filter">
								<X size={13} />
							</button>
						)}
					</div>
				)}
			</div>
			<div ref={scrollRef} className="panel-scroll tree-scroll">
				<div
					ref={treeRef}
					className={`circuit-list tree${drop?.path === '' ? ' drop-root' : ''}`}
					role="tree"
					aria-label={isLibrary ? 'Library contents' : 'Project contents'}
					onKeyDown={onTreeKeyDown}
					onDragOver={rootDragOver}
					onDragLeave={(e) => {
						if (!(e.currentTarget as HTMLElement).contains(e.relatedTarget as Node)) setDrop(null)
					}}
					onDrop={dropOn}
					onContextMenu={(e) => openMenu(e, rootMenu())}
				>
					{renderNodes(visibleNodes, 0, rootKey)}
					{tree.children.length === 0 && (
						<div className="tree-placeholder">
							{isLibrary ? 'This library is empty. Create a circuit to reuse it in your projects.' : 'This project is empty.'}
						</div>
					)}
					{isFiltering && tree.children.length > 0 && visibleNodes.length === 0 && (
						<div className="empty-small">No items match “{filter}”.</div>
					)}
					<div className="tree-drop-tail" />
				</div>
			</div>
			<p className="tree-footer">
				Drag circuits onto the canvas as sub-circuits, or onto folders to organize.
			</p>
			{menu && (
				<Menu
					entries={menu.entries}
					x={menu.x}
					y={menu.y}
					onClose={(reason) => {
						const trigger = menu.trigger
						setMenu(null)
						if (reason === 'escape' || reason === 'tab') trigger?.focus({ preventScroll: true })
					}}
				/>
			)}
			{showLibraries && <LibrariesDialog onClose={() => setShowLibraries(false)} />}
		</div>
	)
}

/** Shown while a user library is open instead of a project. */
function LibraryBanner({ tree }: { tree: Tree }) {
	return (
		<div className="library-banner">
			<BookMarked size={15} />
			<div className="library-banner-text">
				<span className="subtle">Editing library</span>
				<strong className="truncate">{tree.name}</strong>
			</div>
			<button type="button" className="btn btn-sm" onClick={() => void showLibraryManager()} title="Your libraries">
				Libraries
			</button>
			<button type="button" className="icon-btn small" onClick={() => void closeLibrary()} title="Close library and return to your project">
				<X size={14} />
			</button>
		</div>
	)
}
