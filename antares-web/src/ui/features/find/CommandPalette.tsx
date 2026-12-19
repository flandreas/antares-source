// Command search (desktop: `FindMenuAction` + `MenuCommandSearch`): lists all menu bar entries, the project menu
// and the project's items, filtered by the typed words; Enter runs the selected command.
import { useEffect, useMemo, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import { CornerDownLeft, FileText, Plus, Search } from 'lucide-react'
import { engine } from '../../../core/engine'
import type { EditorState, PaletteItem, PaletteNode, ProjectNode } from '../../../core/types'
import { componentAliases, isFrequentFolder, rankCommands, uniqueIds } from './rank'
import { dialogs, useModal } from '../../Dialogs'
import { formatShortcut } from '../../hooks'
import { menuBarActions, menuEntries } from '../../MenuBar'
import { appMenuContributions, type AppMenuId } from '../registry'
import type { MenuEntry } from '../../Menu'
import { exportMenuEntries, projectMenuEntries } from '../../projectMenu'
import { simulationPaletteEntries } from '../simulation'
import { showCommandPalette } from './palette'
import { t } from '../../../i18n/en/find'

export interface PaletteCommand {
	id: string
	label: string
	/** Where the command lives, e.g. "Edit" or "Project › Folder" */
	path: string
	shortcut?: string
	icon?: ReactNode
	enabled: boolean
	/** Listed only when searching, e.g. components to place */
	searchOnly?: boolean
	aliases?: string[]
	keywords?: string
	run: () => void
}

const MENUS: Array<[AppMenuId, () => string]> = [
	['new', () => t('menuNew')],
	['edit', () => t('menuEdit')],
	['view', () => t('menuView')],
	['simulate', () => t('menuSimulation')],
	['tools', () => t('menuTools')],
	['help', () => t('menuHelp')],
]

/** Collects the commands of all menus and the project items for the current state. */
function collect(state: EditorState): PaletteCommand[] {
	const result: PaletteCommand[] = []
	const actions = menuBarActions()
	const add = (id: string, title: string, entries: MenuEntry[]) => {
		let heading = ''
		for (const e of entries) {
			if (e === 'separator') {
				heading = ''
				continue
			}
			if ('heading' in e) {
				heading = e.heading
				continue
			}
			if ('children' in e) {
				add(id, title, [{ heading: e.label }, ...e.children])
				heading = ''
				continue
			}
			// The palette's own menu entry is not listed, nor a command that another menu offers too (Export project)
			if (e.onSelect === showCommandPalette || result.some((r) => r.run === e.onSelect)) continue
			result.push({
				id: `${id}:${heading}:${e.label}`,
				label: e.label,
				path: heading ? `${title} › ${heading}` : title,
				shortcut: e.shortcut,
				icon: e.icon,
				enabled: !e.disabled,
				// "New truth table" finds "New › Truth table…"
				keywords: id === 'new' ? t('newKeywords') : undefined,
				run: e.onSelect,
			})
		}
	}
	for (const [id, title] of MENUS) {
		add(id, title(), actions ? menuEntries(id, state, actions) : appMenuContributions[id].flatMap((c) => c.entries(state)))
	}
	add('simulate-opt', t('menuSimulation'), simulationPaletteEntries(state))
	if (actions) add('project', t('menuProject'), projectMenuEntries(state, actions.showProjects))
	if (state.project) add('export', t('menuExport'), exportMenuEntries(state))
	const visit = (nodes: ProjectNode[], folder: string) => {
		for (const node of nodes) {
			if (node.kind === 'folder') {
				visit(node.children, folder ? `${folder} › ${node.name}` : node.name)
				continue
			}
			result.push({
				id: `item:${node.uuid}`,
				label: node.name,
				path: `${t('openItem', node.kind)}${folder ? ` · ${folder}` : ''}`,
				icon: <FileText size={14} />,
				enabled: !node.isOpen,
				run: () => engine.openItem(node.uuid),
			})
		}
	}
	if (state.project) visit(engine.items ?? [], '')
	// Components of the palette that fit the circuit's type, placed in the middle of the view (next to what is there).
	// Each is listed once, under its group rather than under "Frequently used".
	const canPlace = state.mode === 'edit' && !!state.circuit?.editable && !state.document && state.view === 'circuit' && state.breadcrumbs.length <= 1
	const circuitType = state.circuit?.type
	const placeable = new Map<string, { item: PaletteItem; folder: string; folderEn?: string }>()
	const visitPalette = (nodes: PaletteNode[], folder: string, frequent: boolean, folderEn?: string) => {
		for (const node of nodes) {
			if (node.kind === 'folder') {
				const join = (path: string | undefined, name: string) => (path ? `${path} › ${name}` : name)
				visitPalette(node.children, join(folder, node.name), frequent || isFrequentFolder(node.name), node.en ? join(folderEn, node.en) : folderEn)
			} else if ((!circuitType || node.type === circuitType) && !(frequent && placeable.has(node.key))) {
				placeable.set(node.key, { item: node, folder, folderEn })
			}
		}
	}
	// The project's own circuits (except the open one), placeable as sub-circuits; listed before the library's parts,
	// which may have the same name
	const visitOwn = (nodes: ProjectNode[]) => {
		for (const node of nodes) {
			if (node.kind === 'folder') visitOwn(node.children)
			else if (node.kind === 'circuit' && node.key && !node.isOpen && (!circuitType || node.type === circuitType)) {
				const item: PaletteItem = { kind: 'circuit', key: node.key, name: node.name, type: node.type ?? '' }
				placeable.set(node.key, { item, folder: t('thisProject') })
			}
		}
	}
	if (state.circuit && state.project) visitOwn(engine.items ?? [])
	if (state.circuit) visitPalette(engine.palette, '', false)
	for (const { item, folder, folderEn } of placeable.values()) {
		result.push({
			id: `place:${item.key}`,
			label: item.name,
			path: `${item.kind === 'circuit' ? t('placeSubCircuit') : t('placeComponent')}${folder ? ` · ${folder}` : ''}`,
			// The English folder finds it too ("memory" in the German UI)
			keywords: folderEn,
			icon: <Plus size={14} />,
			enabled: canPlace,
			searchOnly: true,
			aliases: componentAliases(item.name, item.en),
			run: () => engine.placeAtCenter(item.key),
		})
	}
	// Ids are React keys: menus may repeat a label
	return uniqueIds(result)
}

/** Opens the command search. */
export function openCommandPalette() {
	void dialogs.custom<null>((done) => <CommandPalette onClose={() => done(null)} />, 'command-palette')
}

function CommandPalette({ onClose }: { onClose: () => void }) {
	const commands = useMemo(() => collect(engine.state), [])
	const [query, setQuery] = useState('')
	const [active, setActive] = useState(0)
	const list = useRef<HTMLDivElement>(null)
	const modal = useModal<HTMLDivElement>(onClose)
	const matches = useMemo(() => rankCommands(commands, query), [commands, query])

	useEffect(() => setActive(0), [query])
	useEffect(() => {
		list.current?.querySelector('.cmd-item.active')?.scrollIntoView({ block: 'nearest' })
	}, [active])

	const execute = (c: PaletteCommand | undefined) => {
		if (!c?.enabled) return
		onClose()
		// Let the dialog close before the command opens its own dialogs or moves focus
		requestAnimationFrame(() => c.run())
	}

	// Keys of the search field; the results list (focusable, as it scrolls) handles them the same way
	const onKeyDown = (e: KeyboardEvent<HTMLElement>) => {
		// Keep typing away from editor shortcuts; Escape still reaches the dialog
		if (e.key !== 'Escape') e.stopPropagation()
		if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
			e.preventDefault()
			if (matches.length === 0) return
			const delta = e.key === 'ArrowDown' ? 1 : -1
			setActive((active + delta + matches.length) % matches.length)
		} else if (e.key === 'PageDown' || e.key === 'PageUp') {
			e.preventDefault()
			const delta = e.key === 'PageDown' ? 8 : -8
			setActive(Math.max(0, Math.min(matches.length - 1, active + delta)))
		} else if (e.key === 'Enter') {
			e.preventDefault()
			execute(matches[active])
		}
	}

	return (
		<div ref={modal} className="dialog-backdrop cmd-backdrop" onPointerDown={(e) => e.target === e.currentTarget && onClose()}>
			<div className="cmd-palette" role="dialog" aria-modal="true" aria-label={t('findCommand')} tabIndex={-1}>
				<div className="cmd-search">
					<Search size={16} />
					<input
						autoFocus
						value={query}
						placeholder={t('paletteSearch')}
						aria-label={t('findCommand')}
						aria-controls="cmd-results"
						aria-activedescendant={matches[active] ? `cmd-${active}` : undefined}
						spellCheck={false}
						onChange={(e) => setQuery(e.target.value)}
						onKeyDown={onKeyDown}
					/>
				</div>
				{/* Without results, the list is no listbox (one needs options) but says why it's empty */}
				<div
					className="cmd-results"
					id="cmd-results"
					role={matches.length > 0 ? 'listbox' : undefined}
					aria-label={matches.length > 0 ? t('results', matches.length) : undefined}
					tabIndex={0}
					onKeyDown={onKeyDown}
					ref={list}
				>
					{matches.length === 0 && <div className="empty-small">{t('noMatchingCommands', query.trim())}</div>}
					{matches.map((c, i) => (
						<div
							key={c.id}
							id={`cmd-${i}`}
							role="option"
							aria-selected={i === active}
							aria-disabled={!c.enabled}
							className={`cmd-item${i === active ? ' active' : ''}${c.enabled ? '' : ' disabled'}`}
							onPointerMove={() => i !== active && setActive(i)}
							onClick={() => execute(c)}
						>
							<span className="cmd-icon">{c.icon}</span>
							<span className="cmd-text">
								<span className="cmd-label">{c.label}</span>
								<span className="cmd-path">{c.path}</span>
							</span>
							{c.shortcut && <kbd className="cmd-shortcut">{formatShortcut(c.shortcut)}</kbd>}
						</div>
					))}
				</div>
				<div className="cmd-footer">
					<span>
						<kbd>↑</kbd>
						<kbd>↓</kbd> {t('toChoose')}
					</span>
					<span>
						<kbd>
							<CornerDownLeft size={10} />
						</kbd> {t('toRun')}
					</span>
					<span>
						<kbd>Esc</kbd> {t('toClose')}
					</span>
					<span className="cmd-count">{t('results', matches.length)}</span>
				</div>
			</div>
		</div>
	)
}
