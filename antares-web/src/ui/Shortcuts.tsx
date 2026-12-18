import { useMemo, useState } from 'react'
import { Search, X } from 'lucide-react'
import { commands } from './commands'
import { DialogFrame } from './Dialogs'
import { shortcutDocs } from './features/registry'
import { formatShortcut } from './hooks'
import { wiringHints } from './Preferences'
import { useConnectMethod } from './preferenceStore'
import { PROJECTS_SHORTCUT } from './projectMenu'
import { t } from '../i18n/en/menus'

/** Canvas gestures and global shortcuts not tied to a single command entry. */
const extraShortcuts = (wiring: ReturnType<typeof wiringHints>) => [
	{ group: 'View', label: t('toggleSidebar'), keys: formatShortcut('Mod+\\') },
	{ group: 'General', label: t('openProject'), keys: formatShortcut(PROJECTS_SHORTCUT) },
	{ group: 'Help', label: t('shortcuts'), keys: '?' },
	{ group: 'Canvas', label: t('pan'), keys: t('panKeys') },
	{ group: 'Canvas', label: t('zoomAtPointer'), keys: t('zoomAtPointerKeys', formatShortcut('Mod')) },
	{ group: 'Canvas', label: t('connectPins'), keys: wiring.connectKeys },
	{ group: 'Canvas', label: t('branchWire'), keys: wiring.branchKeys },
	{ group: 'Canvas', label: t('moveSelection'), keys: t('arrowKeys') },
	{ group: 'Canvas', label: t('moveSelectionStep'), keys: t('moveSelectionStepKeys', formatShortcut('Alt'), formatShortcut('Shift')) },
	{ group: 'Canvas', label: t('cancelDrag'), keys: 'Esc' },
	{ group: 'Canvas', label: t('leaveSubCircuit'), keys: 'Esc' },
	{ group: 'Canvas', label: t('openSideView'), keys: t('openSideViewKeys', formatShortcut('Alt')) },
]

/** Shortcut groups by their English names, as commands and features give them. */
const GROUP_NAMES = {
	Edit: 'groupEdit',
	Arrange: 'groupArrange',
	View: 'groupView',
	Simulation: 'groupSimulation',
	General: 'groupGeneral',
	Help: 'groupHelp',
	Canvas: 'groupCanvas',
	Tools: 'groupTools',
	'Drawing tools': 'groupDrawingTools',
	'State machine': 'groupStateMachine',
	'Truth table': 'groupTruthTable',
} as const

/** The translated name of shortcut [group]; groups given already translated are kept. */
const groupName = (group: string) => (group in GROUP_NAMES ? t(GROUP_NAMES[group as keyof typeof GROUP_NAMES]) : group)

export function ShortcutsDialog({ onClose }: { onClose: () => void }) {
	const [query, setQuery] = useState('')
	const wiring = wiringHints(useConnectMethod())

	const groups = useMemo(() => {
		const map = new Map<string, Array<{ label: string; keys: string }>>()
		const add = (group: string, label: string, keys: string) => {
			if (!map.has(group)) map.set(group, [])
			const list = map.get(group)!
			if (!list.some((x) => x.label === label)) list.push({ label, keys })
		}
		for (const c of commands) {
			if (!c.shortcut) continue
			add(groupName(c.group), c.label, formatShortcut(c.shortcut))
		}
		for (const e of shortcutDocs) {
			add(groupName(e.group), e.label, formatShortcut(e.keys))
		}
		for (const e of extraShortcuts(wiring)) {
			add(groupName(e.group), e.label, e.keys)
		}
		const q = query.trim().toLowerCase()
		if (!q) return [...map]
		const filtered: Array<[string, Array<{ label: string; keys: string }>]> = []
		for (const [group, items] of map) {
			const matched = items.filter(
				(i) =>
					i.label.toLowerCase().includes(q) ||
					i.keys.toLowerCase().includes(q) ||
					group.toLowerCase().includes(q),
			)
			if (matched.length > 0) filtered.push([group, matched])
		}
		return filtered
	}, [wiring, query])

	return (
		<DialogFrame title={t('shortcuts')} onCancel={onClose} wide>
			<div className="shortcuts-toolbar">
				<div className="search shortcuts-search">
					<Search size={14} />
					<input
						autoFocus
						value={query}
						onChange={(e) => setQuery(e.target.value)}
						placeholder={t('filterShortcuts')}
						aria-label={t('filterShortcutsLabel')}
						onKeyDown={(e) => {
							if (e.key === 'Escape' && query) {
								e.preventDefault()
								e.stopPropagation()
								setQuery('')
							}
						}}
					/>
					{query && (
						<button type="button" className="icon-btn small" onClick={() => setQuery('')} aria-label={t('clearFilter')}>
							<X size={13} />
						</button>
					)}
				</div>
			</div>
			<div className="shortcuts" tabIndex={0} role="region" aria-label={t('shortcuts')}>
				{groups.length === 0 ? (
					<div className="empty-small">{t('noShortcutMatch', query)}</div>
				) : (
					groups.map(([group, items]) => (
						<section key={group}>
							<h3>{group}</h3>
							<dl>
								{items.map((i) => (
									<div key={i.label} className="shortcut-row">
										<dt>{i.label}</dt>
										<dd>
											<kbd>{i.keys}</kbd>
										</dd>
									</div>
								))}
							</dl>
						</section>
					))
				)}
			</div>
		</DialogFrame>
	)
}
