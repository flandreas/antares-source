import { useMemo, useState } from 'react'
import { Search, X } from 'lucide-react'
import { commands } from './commands'
import { DialogFrame } from './Dialogs'
import { shortcutDocs } from './features/registry'
import { formatShortcut } from './hooks'
import { useConnectMethod, wiringHints } from './Preferences'
import { PROJECTS_SHORTCUT } from './projectMenu'

/** Canvas gestures and global shortcuts not tied to a single command entry. */
const extraShortcuts = (wiring: ReturnType<typeof wiringHints>) => [
	{ group: 'View', label: 'Toggle sidebar', keys: formatShortcut('Mod+\\') },
	{ group: 'General', label: 'Open a project', keys: formatShortcut(PROJECTS_SHORTCUT) },
	{ group: 'Help', label: 'Keyboard shortcuts', keys: '?' },
	{ group: 'Canvas', label: 'Pan', keys: 'Space + drag, scroll, or two-finger swipe' },
	{ group: 'Canvas', label: 'Zoom at pointer', keys: `Pinch or ${formatShortcut('Mod')} + scroll` },
	{ group: 'Canvas', label: 'Connect pins', keys: wiring.connectKeys },
	{ group: 'Canvas', label: 'Branch a wire', keys: wiring.branchKeys },
	{ group: 'Canvas', label: 'Move selection', keys: 'Arrow keys' },
	{ group: 'Canvas', label: 'Move selection by one unit / far', keys: `${formatShortcut('Alt')} / ${formatShortcut('Shift')} + arrow keys` },
	{ group: 'Canvas', label: 'Cancel dragging, or clear the selection', keys: 'Esc' },
	{ group: 'Canvas', label: 'Leave sub-circuit', keys: 'Esc' },
	{ group: 'Canvas', label: 'Open a sub-circuit in a separate view', keys: `${formatShortcut('Alt')} + double-click` },
]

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
			add(c.group, c.label, formatShortcut(c.shortcut))
		}
		for (const e of shortcutDocs) {
			add(e.group, e.label, formatShortcut(e.keys))
		}
		for (const e of extraShortcuts(wiring)) {
			add(e.group, e.label, e.keys)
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
		<DialogFrame title="Keyboard shortcuts" onCancel={onClose} wide>
			<div className="shortcuts-toolbar">
				<div className="search shortcuts-search">
					<Search size={14} />
					<input
						autoFocus
						value={query}
						onChange={(e) => setQuery(e.target.value)}
						placeholder="Filter shortcuts…"
						aria-label="Filter keyboard shortcuts"
						onKeyDown={(e) => {
							if (e.key === 'Escape' && query) {
								e.preventDefault()
								e.stopPropagation()
								setQuery('')
							}
						}}
					/>
					{query && (
						<button type="button" className="icon-btn small" onClick={() => setQuery('')} aria-label="Clear filter">
							<X size={13} />
						</button>
					)}
				</div>
				<span className="shortcuts-note subtle">Changes are saved automatically in this browser.</span>
			</div>
			<div className="shortcuts">
				{groups.length === 0 ? (
					<div className="empty-small">No shortcuts match “{query}”.</div>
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
