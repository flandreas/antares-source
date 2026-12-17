import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { ChevronDown, Plus, X } from 'lucide-react'
import { engine } from '../core/engine'
import { ErrorBoundary } from './ErrorBoundary'
import { MenuButton, type MenuEntry } from './Menu'
import { circuitPanels, documentInspectors } from './features/registry'
import { useStoredState } from './hooks'
import { itemNames, kindTitle } from './projectActions'
import { useConnectMethod, wiringHints } from './Preferences'
import type { EditorState, PropertyChoice, PropertyDescriptor } from '../core/types'

const groupLabels: Record<string, string> = {
	general: 'Properties',
	appearance: 'Appearance',
	ports: 'Ports',
	simulation: 'Simulation',
	documentation: 'Documentation',
}

const groupLabel = (g: string) => groupLabels[g] ?? g.charAt(0).toUpperCase() + g.slice(1)

export function Inspector({ state, onClose }: { state: EditorState; onClose?: () => void }) {
	const [tab, setTab] = useStoredState('antares.inspectorTab', 'properties')
	const closeButton = onClose ? (
		<button type="button" className="icon-btn small panel-close" onClick={onClose} aria-label="Close inspector" title="Close inspector">
			<X size={15} />
		</button>
	) : null

	if (state.document) {
		const DocumentInspector = documentInspectors[state.document.kind]
		return (
			<aside className="inspector">
				<header className="inspector-header inspector-header-row">
					<div className="inspector-header-main">
						<div className="inspector-kind">{kindTitle(state.document.kind)}</div>
						<h2 className="truncate">{state.document.name}</h2>
					</div>
					{closeButton}
				</header>
				<div className="panel-scroll inspector-body">
					{DocumentInspector ? (
						<ErrorBoundary key={state.document.uuid} label="The properties">
							<DocumentInspector state={state} />
						</ErrorBoundary>
					) : (
						<div className="empty-small">No properties.</div>
					)}
				</div>
			</aside>
		)
	}

	const panel = state.circuit ? circuitPanels.find((p) => p.id === tab) : undefined
	const tabs =
		state.circuit && circuitPanels.length > 0 ? (
			<div className="inspector-tabs-bar">
				<InspectorTabs tabs={[{ id: 'properties', label: 'Properties' }, ...circuitPanels]} selected={panel?.id ?? 'properties'} onSelect={setTab} />
				{closeButton}
			</div>
		) : closeButton ? (
			<div className="inspector-tabs-bar inspector-tabs-bar-only-close">{closeButton}</div>
		) : null

	if (panel) {
		const Panel = panel.component
		return (
			<aside className="inspector">
				{tabs}
				<ErrorBoundary key={`${panel.id}:${state.circuit?.uuid}`} label={`The ${panel.label} panel`}>
					<Panel state={state} />
				</ErrorBoundary>
			</aside>
		)
	}

	return <PropertiesInspector state={state} tabs={tabs} />
}

const TAB_GAP = 10
const TABS_PADDING = 24

/**
 * The inspector's tabs. Tabs that don't fit go into a "More" menu; the selected tab always stays visible.
 * Widths are measured on a hidden copy of all tabs.
 */
function InspectorTabs({ tabs, selected, onSelect }: { tabs: Array<{ id: string; label: string }>; selected: string; onSelect: (id: string) => void }) {
	const row = useRef<HTMLDivElement>(null)
	const measure = useRef<HTMLDivElement>(null)
	const [visible, setVisible] = useState<string[]>(() => tabs.map((t) => t.id))
	const ids = tabs.map((t) => t.id).join('|')

	useLayoutEffect(() => {
		const rowEl = row.current
		const measureEl = measure.current
		if (!rowEl || !measureEl) return
		const update = () => {
			const [moreWidth, ...widths] = [...measureEl.children].map((el) => el.getBoundingClientRect().width)
			const available = rowEl.clientWidth - TABS_PADDING
			const total = (list: number[]) => list.reduce((sum, w) => sum + w + TAB_GAP, -TAB_GAP)
			let shown = tabs.map((t) => t.id)
			if (total(widths) > available) {
				// The selected tab first, then the others in order while they fit next to the "More" button
				const first = tabs.findIndex((t) => t.id === selected)
				const order = [first, ...tabs.map((_, i) => i).filter((i) => i !== first)].filter((i) => i >= 0)
				const kept: number[] = []
				for (const i of order) {
					if (kept.length === 0 || total([...kept, i].map((k) => widths[k])) + TAB_GAP + moreWidth <= available) kept.push(i)
				}
				shown = tabs.filter((_, i) => kept.includes(i)).map((t) => t.id)
			}
			setVisible((old) => (old.join('|') === shown.join('|') ? old : shown))
		}
		update()
		const observer = new ResizeObserver(update)
		observer.observe(rowEl)
		observer.observe(measureEl)
		return () => observer.disconnect()
		// tabs is covered by ids
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [ids, selected])

	const hidden = tabs.filter((t) => !visible.includes(t.id))
	const tab = (t: { id: string; label: string }) => (
		<button
			key={t.id}
			type="button"
			role="tab"
			aria-selected={selected === t.id}
			className={selected === t.id ? 'selected' : ''}
			onClick={() => onSelect(t.id)}
		>
			{t.label}
		</button>
	)
	return (
		<div className="tabs inspector-tabs" role="tablist" ref={row}>
			{tabs.filter((t) => visible.includes(t.id)).map(tab)}
			{hidden.length > 0 && (
				<MenuButton
					className="inspector-more"
					title="More panels"
					align="right"
					entries={() => hidden.map((t): MenuEntry => ({ label: t.label, onSelect: () => onSelect(t.id) }))}
				>
					More <ChevronDown size={13} />
				</MenuButton>
			)}
			<div className="tabs-measure" ref={measure} aria-hidden="true">
				<span className="inspector-more">
					More <ChevronDown size={13} />
				</span>
				{tabs.map((t) => (
					<span key={t.id}>{t.label}</span>
				))}
			</div>
		</div>
	)
}

function PropertiesInspector({ state, tabs }: { state: EditorState; tabs: React.ReactNode }) {
	const sheet = state.circuit ? engine.properties : null

	if (!sheet) {
		const createQuickCircuit = () => {
			const existing = itemNames('circuit')
			let name = 'Circuit'
			if (existing.includes(name)) {
				let i = 2
				while (existing.includes(`Circuit ${i}`)) i++
				name = `Circuit ${i}`
			}
			engine.createCircuit(name, 'digital')
		}
		return (
			<aside className="inspector">
				{tabs}
				<div className="inspector-empty">
					{!state.circuit && state.project ? (
						<div className="inspector-empty-state">
							<strong>No circuit open</strong>
							<span>Choose a circuit from the project tree or create a new one.</span>
							{state.mode === 'edit' && (
								<button type="button" className="btn btn-sm" onClick={createQuickCircuit}>
									<Plus size={14} /> New circuit
								</button>
							)}
						</div>
					) : (
						'Select a component to edit its properties.'
					)}
				</div>
			</aside>
		)
	}

	const editable = sheet.editable && state.mode === 'edit'
	const groups = new Map<string, PropertyDescriptor[]>()
	// The component ID is shown in the header; other read-only details go last in their group
	const ordered = sheet.properties
		.filter((p) => p.key !== 'id')
		.sort((a, b) => Number(a.type === 'readonly') - Number(b.type === 'readonly'))
	for (const p of ordered) {
		if (!groups.has(p.group)) groups.set(p.group, [])
		groups.get(p.group)!.push(p)
	}
	const beanKey = `${sheet.title}|${sheet.subtitle}`

	return (
		<aside className="inspector">
			{tabs}
			<header className="inspector-header">
				<div className="inspector-kind">{sheet.isCircuit ? 'Circuit' : state.selectionCount > 1 ? 'Selection' : 'Component'}</div>
				<h2 className="truncate" title={sheet.title}>
					{sheet.title}
				</h2>
				{sheet.subtitle && <span className="inspector-sub">{sheet.subtitle}</span>}
			</header>
			<div className="panel-scroll inspector-body">
				{state.mode === 'simulate' && <div className="hint">Stop the simulation to change properties.</div>}
				{ordered.length === 0 && (
					<div className="empty-small">
						{sheet.isCircuit ? 'Select a component to edit its properties.' : 'This component has no editable properties.'}
					</div>
				)}
				{[...groups].map(([group, props]) => (
					<section key={group} className="prop-group">
						<h3>{groupLabel(group)}</h3>
						{props.map((p) => (
							<PropertyRow key={`${beanKey}|${p.key}`} property={p} editable={editable} />
						))}
					</section>
				))}
				{sheet.isCircuit && <CircuitHelp />}
			</div>
		</aside>
	)
}

function CircuitHelp() {
	const wiring = wiringHints(useConnectMethod())
	return (
		<section className="prop-group tips">
			<h3>Tips</h3>
			<ul>
				<li>{wiring.connect}</li>
				<li>{wiring.branch}</li>
				<li>Use “Circuit Input” and “Circuit Output” to give this circuit pins when it’s used as a sub-circuit.</li>
				<li>Select several parts with a selection rectangle or Shift-click.</li>
			</ul>
		</section>
	)
}

function PropertyRow({ property: p, editable }: { property: PropertyDescriptor; editable: boolean }) {
	const readOnly = !editable || p.type === 'readonly'
	const id = `prop-${p.key}`
	const control = (() => {
		if (p.type === 'boolean') {
			return (
				<label className="switch">
					<input
						id={id}
						type="checkbox"
						checked={p.value === true}
						disabled={readOnly}
						onChange={(e) => engine.setProperty(p.key, e.target.checked)}
					/>
					<span className="switch-track" />
				</label>
			)
		}
		if ((p.type === 'choice' || p.type === 'color') && p.choices) {
			return (
				<div className="select-wrap">
					{p.type === 'color' && <ColorDot choice={p.choices.find((c) => c.id === p.value)} />}
					<select
						id={id}
						className="input select"
						value={p.value === null ? '' : String(p.value)}
						disabled={readOnly}
						onChange={(e) => engine.setProperty(p.key, e.target.value)}
					>
						{p.value === null && !p.choices.some((c) => c.id === '') && <option value="">Default</option>}
						{p.choices.map((c) => (
							<option key={c.id} value={c.id}>
								{c.label}
							</option>
						))}
					</select>
				</div>
			)
		}
		if (p.type === 'readonly' && typeof p.value !== 'object') {
			const text = typeof p.value === 'boolean' ? (p.value ? 'Yes' : 'No') : String(p.value ?? '—')
			return <div className="prop-static">{text}</div>
		}
		return <TextField id={id} property={p} readOnly={readOnly} />
	})()

	return (
		<div className={`prop-row${p.type === 'multiline' ? ' stacked' : ''}${p.type === 'boolean' ? ' inline' : ''}`}>
			<label htmlFor={id} className="prop-label" title={p.label}>
				{p.label}
			</label>
			<div className="prop-control">{control}</div>
		</div>
	)
}

function ColorDot({ choice }: { choice?: PropertyChoice }) {
	return <span className="color-dot" style={{ background: choice?.color ?? 'transparent' }} />
}

/** A text or number field that commits on blur or Enter, and reverts on Escape. */
function TextField({ id, property: p, readOnly }: { id: string; property: PropertyDescriptor; readOnly: boolean }) {
	const external = p.value === null || p.value === undefined ? '' : String(p.value)
	const [value, setValue] = useState(external)
	const [focused, setFocused] = useState(false)
	const reverting = useRef(false)
	const input = useRef<HTMLInputElement | null>(null)
	useEffect(() => {
		if (!focused) setValue(external)
	}, [external, focused])

	const numeric = p.type === 'integer' || p.type === 'number'
	const commit = () => {
		if (reverting.current) {
			reverting.current = false
			setValue(external)
			return
		}
		if (value === external) return
		// A number field reads as empty while its text isn't a number (e.g. "1e"), which must not clear the value
		if (numeric && p.optional && value.trim() === '' && !input.current?.validity.badInput) {
			engine.setProperty(p.key, null)
		} else if (numeric) {
			const n = Number(value)
			if (value.trim() === '' || Number.isNaN(n) || (p.type === 'integer' && !Number.isInteger(n))) {
				setValue(external)
				engine.message('warning', p.label, p.type === 'integer' ? 'Please enter a whole number.' : 'Please enter a number.')
				return
			}
			if ((p.min !== null && n < p.min) || (p.max !== null && n > p.max)) {
				setValue(external)
				engine.message('warning', p.label, `Please enter a value between ${p.min ?? '−∞'} and ${p.max ?? '∞'}.`)
				return
			}
			engine.setProperty(p.key, n)
		} else {
			engine.setProperty(p.key, value)
		}
	}

	const common = {
		id,
		className: 'input',
		value,
		readOnly,
		onFocus: () => setFocused(true),
		onBlur: () => {
			setFocused(false)
			commit()
		},
	}

	if (p.type === 'multiline') {
		return (
			<textarea
				{...common}
				rows={3}
				onChange={(e) => setValue(e.target.value)}
				onKeyDown={(e) => {
					if (e.key === 'Escape') {
						reverting.current = true
						;(e.target as HTMLTextAreaElement).blur()
					}
					if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) (e.target as HTMLTextAreaElement).blur()
				}}
			/>
		)
	}
	return (
		<input
			{...common}
			ref={input}
			type={numeric ? 'number' : 'text'}
			min={p.min ?? undefined}
			max={p.max ?? undefined}
			step={p.type === 'integer' ? 1 : 'any'}
			placeholder={numeric && p.optional ? 'None' : undefined}
			inputMode={numeric ? 'decimal' : undefined}
			onChange={(e) => setValue(e.target.value)}
			onKeyDown={(e) => {
				if (e.key === 'Enter') (e.target as HTMLInputElement).blur()
				if (e.key === 'Escape') {
					reverting.current = true
					;(e.target as HTMLInputElement).blur()
				}
			}}
		/>
	)
}
