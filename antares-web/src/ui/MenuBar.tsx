import { useRef, useState } from 'react'
import { ArrowLeft, Cpu, FolderPlus, Menu as MenuIcon, Search, Waves } from 'lucide-react'
import type { EditorState } from '../core/types'
import { command } from './commands'
import { appMenuContributions, newItemActions, type AppMenuId } from './features/registry'
import { showCommandPalette } from './features/find/palette'
import { focusActiveCanvas, Menu, type MenuEntry } from './Menu'
import { exportMenuEntries } from './projectMenu'
import { useMediaQuery } from './hooks'
import { newCircuit, newProject } from './projectActions'
import { language } from '../i18n'
import { t } from '../i18n/en/menus'
import { t as common } from '../i18n/en/common'

export interface MenuBarActions {
	showProjects: () => void
	toggleSidebar: () => void
	toggleInspector: () => void
	toggleTheme: () => void
	showShortcuts: () => void
	showPreferences: () => void
	showAbout: () => void
}

const titles = {
	new: 'menuNew',
	edit: 'menuEdit',
	view: 'menuView',
	simulate: 'menuSimulate',
	tools: 'menuTools',
	help: 'menuHelp',
} as const satisfies Record<AppMenuId, string>

/** The translated title of [menu]. */
const title = (menu: AppMenuId) => t(titles[menu])

/** Turns a command into a menu entry for the current state. */
const entry = (state: EditorState, id: string, label?: string): MenuEntry => {
	const c = command(id)
	return { label: label ?? c.label, shortcut: c.shortcut, disabled: !c.enabled(state), onSelect: c.run }
}

function builtIn(menu: AppMenuId, state: EditorState, actions: MenuBarActions): MenuEntry[] {
	switch (menu) {
		case 'new': {
			// Items are created in the open project (or library) while editing, like with the project panel's New button
			const disabled = !state.project || state.mode !== 'edit'
			return [
				{ label: t('newCircuitItem'), icon: <Cpu size={15} />, shortcut: command('newCircuit').shortcut, disabled, onSelect: () => void newCircuit() },
				{ label: t('newAnalogCircuit'), icon: <Waves size={15} />, disabled, onSelect: () => void newCircuit('analog') },
				...newItemActions.map((a): MenuEntry => ({ label: a.label, icon: a.icon, disabled, onSelect: () => void a.run() })),
				'separator',
				{ label: t('newProjectItem'), icon: <FolderPlus size={15} />, onSelect: () => void newProject() },
			]
		}
		case 'edit':
			return [
				entry(state, 'undo'),
				entry(state, 'redo'),
				'separator',
				entry(state, 'cut'),
				entry(state, 'copy'),
				entry(state, 'paste'),
				entry(state, 'duplicate'),
				entry(state, 'delete'),
				'separator',
				entry(state, 'selectAll'),
				'separator',
				entry(state, 'rotateRight'),
				entry(state, 'rotateLeft'),
				entry(state, 'group'),
				entry(state, 'ungroup'),
			]
		case 'view':
			return [
				entry(state, 'zoomIn'),
				entry(state, 'zoomOut'),
				entry(state, 'zoomFit'),
				entry(state, 'zoomSelection'),
				entry(state, 'zoomNormal'),
				'separator',
				entry(state, 'toggleSymbol', state.view === 'symbol' ? t('showCircuit') : t('showSymbol')),
				'separator',
				{ label: t('toggleSidebar'), shortcut: 'Mod+\\', onSelect: actions.toggleSidebar },
				{ label: t('toggleInspector'), onSelect: actions.toggleInspector },
				{ label: t('toggleDarkTheme'), onSelect: actions.toggleTheme },
			]
		case 'simulate':
			return [
				entry(state, 'simulate', state.mode === 'simulate' ? t('stopSimulation') : t('startSimulation')),
				entry(state, 'pause', state.paused ? t('resume') : t('pauseSimulation')),
				entry(state, 'step'),
				entry(state, 'stepEdge'),
				entry(state, 'restart'),
			]
		case 'tools':
			return [{ label: t('preferences'), onSelect: actions.showPreferences }]
		case 'help':
			return [
				{ label: t('shortcuts'), shortcut: '?', onSelect: actions.showShortcuts },
				'separator',
				{ label: t('website'), onSelect: () => window.open('https://www.antarescircuit.io', '_blank', 'noopener') },
				{ label: t('about'), onSelect: actions.showAbout },
			]
	}
}

/** Menus whose built-in entries (Preferences, About) come last, after those of the features. */
const builtInLast: AppMenuId[] = ['tools', 'help']

/** Combines built-in entries with feature contributions (separators are normalized by [Menu]). */
export function menuEntries(menu: AppMenuId, state: EditorState, actions: MenuBarActions): MenuEntry[] {
	const contributions = appMenuContributions[menu]
	const contributed = [...contributions.filter((c) => !c.last), ...contributions.filter((c) => c.last)].map((c) => c.entries(state))
	const own = builtIn(menu, state, actions)
	const groups = builtInLast.includes(menu) ? [...contributed, own] : [own, ...contributed]
	const result: MenuEntry[] = []
	for (const group of groups) {
		if (group.length === 0) continue
		if (result.length > 0) result.push('separator')
		result.push(...group)
	}
	return result
}

let currentActions: MenuBarActions | null = null

/** The actions of the mounted menu bar, for features that list all menu entries (e.g. the command search). */
export const menuBarActions = (): MenuBarActions | null => currentActions

/**
 * The application menus New, Edit, View, Simulation, Tools and Help: a menu bar on wide screens, otherwise behind one
 * menu button, which keeps the top bar uncluttered on laptops, tablets and phones.
 */
export function MenuBar({ state, actions }: { state: EditorState; actions: MenuBarActions }) {
	currentActions = actions
	// Wide enough for the menus next to the project and circuit names (German menu names are longer)
	const wide = useMediaQuery(`(min-width: ${language === 'de' ? 1600 : 1400}px) and (pointer: fine)`)
	return wide ? <InlineMenus state={state} actions={actions} /> : <CompactMenu state={state} actions={actions} />
}

/** One button per menu; while one is open, pointing at another (or ←/→) switches to it. */
function InlineMenus({ state, actions }: { state: EditorState; actions: MenuBarActions }) {
	const [open, setOpen] = useState<{ id: AppMenuId; x: number; y: number } | null>(null)
	const nav = useRef<HTMLElement>(null)
	const buttons = useRef<Partial<Record<AppMenuId, HTMLButtonElement | null>>>({})
	// Below 1800 px the names of project and circuit need the room of New, whose items the project panel also offers
	const roomy = useMediaQuery('(min-width: 1800px)')
	const ids = (Object.keys(titles) as AppMenuId[]).filter((id) => roomy || id !== 'new')
	const show = (id: AppMenuId) => {
		const r = buttons.current[id]!.getBoundingClientRect()
		setOpen({ id, x: r.left, y: r.bottom + 4 })
	}
	const step = (delta: number) => open && show(ids[(ids.indexOf(open.id) + delta + ids.length) % ids.length])
	return (
		<nav ref={nav} className="menubar inline" aria-label={t('mainMenu')}>
			{ids.map((id) => (
				<button
					key={id}
					ref={(el) => {
						buttons.current[id] = el
					}}
					type="button"
					className={`menubar-item${open?.id === id ? ' pressed' : ''}`}
					aria-haspopup="menu"
					aria-expanded={open?.id === id}
					onClick={() => (open?.id === id ? setOpen(null) : show(id))}
					onPointerEnter={() => open && open.id !== id && show(id)}
				>
					{title(id)}
				</button>
			))}
			{open && (
				<Menu
					key={`menu-${open.id}`}
					entries={menuEntries(open.id, state, actions)}
					x={open.x}
					y={open.y}
					minWidth={230}
					plain
					triggerRef={nav}
					onBack={() => step(-1)}
					onForward={() => step(1)}
					onClose={(reason) => {
						const id = open.id
						setOpen(null)
						if (reason === 'escape' || reason === 'tab') buttons.current[id]?.focus({ preventScroll: true })
						else if (reason === 'select') focusActiveCanvas()
					}}
				/>
			)}
		</nav>
	)
}

function CompactMenu({ state, actions }: { state: EditorState; actions: MenuBarActions }) {
	const [open, setOpen] = useState<{ id: AppMenuId | 'all' | 'export'; x: number; y: number } | null>(null)
	const buttonRef = useRef<HTMLButtonElement | null>(null)
	const ids = Object.keys(titles) as AppMenuId[]

	const toggle = () => {
		if (open) {
			setOpen(null)
			return
		}
		const r = buttonRef.current!.getBoundingClientRect()
		setOpen({ id: 'all', x: r.left, y: r.bottom + 4 })
	}

	const entries = ({ id, x, y }: { id: AppMenuId | 'all' | 'export'; x: number; y: number }): MenuEntry[] => {
		if (id === 'all') {
			return [
				{ label: t('findCommand'), icon: <Search size={15} />, shortcut: 'Mod+K', onSelect: showCommandPalette },
				'separator',
				...ids.map(
					(menu): MenuEntry => ({
						label: title(menu),
						submenu: true,
						keepOpen: true,
						onSelect: () => setOpen({ id: menu, x, y }),
					}),
				),
				...(state.project
					? ([
							'separator',
							{
								label: t('export'),
								submenu: true,
								keepOpen: true,
								onSelect: () => setOpen({ id: 'export', x, y }),
							},
						] as MenuEntry[])
					: []),
			]
		}
		if (id === 'export') {
			return [
				{
					label: common('back'),
					icon: <ArrowLeft size={15} />,
					back: true,
					keepOpen: true,
					onSelect: () => setOpen({ id: 'all', x, y }),
				},
				'separator',
				...exportMenuEntries(state),
			]
		}
		return [
			{
				label: common('back'),
				icon: <ArrowLeft size={15} />,
				back: true,
				keepOpen: true,
				onSelect: () => setOpen({ id: 'all', x, y }),
			},
			'separator',
			{ heading: title(id) },
			...menuEntries(id, state, actions),
		]
	}

	return (
		<nav className="menubar" aria-label={t('mainMenu')}>
			<button
				ref={buttonRef}
				type="button"
				className={`icon-btn menubar-trigger${open ? ' pressed' : ''}`}
				aria-label={t('menu')}
				title={t('menu')}
				aria-haspopup="menu"
				aria-expanded={!!open}
				onClick={toggle}
			>
				<MenuIcon size={17} />
			</button>
			{open && (
				<Menu
					key={`menu-${open.id}`}
					entries={entries(open)}
					x={open.x}
					y={open.y}
					minWidth={230}
					plain
					triggerRef={buttonRef}
					onBack={open.id !== 'all' ? () => setOpen({ id: 'all', x: open.x, y: open.y }) : undefined}
					onClose={(reason) => {
						setOpen(null)
						if (reason === 'escape' || reason === 'tab') {
							buttonRef.current?.focus({ preventScroll: true })
						} else if (reason === 'select') {
							focusActiveCanvas()
						}
					}}
				/>
			)}
		</nav>
	)
}
