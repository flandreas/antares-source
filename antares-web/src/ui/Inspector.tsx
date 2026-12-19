import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { ChevronDown, Plus, X } from 'lucide-react'
import { engine } from '../core/engine'
import { dialogs } from './Dialogs'
import { ErrorBoundary } from './ErrorBoundary'
import { MenuButton, type MenuEntry } from './Menu'
import { circuitPanels, documentInspectors } from './features/registry'
import { useEngine, useStoredState } from './hooks'
import { itemNames, kindTitle } from './projectActions'
import { wiringHints } from './wiring'
import { useConnectMethod } from './preferenceStore'
import type { EditorState, PropertyChoice, PropertyDescriptor } from '../core/types'
import { t } from '../i18n/en/inspector'

const groupLabels = {
	general: 'groupGeneral',
	appearance: 'groupAppearance',
	ports: 'groupPorts',
	simulation: 'groupSimulation',
	documentation: 'groupDocumentation',
} as const

const groupLabel = (g: string) =>
	g in groupLabels ? t(groupLabels[g as keyof typeof groupLabels]) : g.charAt(0).toUpperCase() + g.slice(1)

export function Inspector({ state, onClose }: { state: EditorState; onClose?: () => void }) {
	const [tab, setTab] = useStoredState('antares.inspectorTab', 'properties')
	const closeButton = onClose ? (
		<button type="button" className="icon-btn small panel-close" onClick={onClose} aria-label={t('closeInspector')} title={t('closeInspector')}>
			<X size={15} />
		</button>
	) : null

	if (state.document) {
		const DocumentInspector = documentInspectors[state.document.kind]
		return (
			<aside className="inspector" aria-label={t('inspector')}>
				<header className="inspector-header inspector-header-row">
					<div className="inspector-header-main">
						<div className="inspector-kind">{kindTitle(state.document.kind)}</div>
						<h2 className="truncate">{state.document.name}</h2>
					</div>
					{closeButton}
				</header>
				<div className="panel-scroll inspector-body">
					{DocumentInspector ? (
						<ErrorBoundary key={state.document.uuid} label={t('theProperties')}>
							<DocumentInspector state={state} />
						</ErrorBoundary>
					) : (
						<div className="empty-small">{t('noProperties')}</div>
					)}
				</div>
			</aside>
		)
	}

	const panel = state.circuit ? circuitPanels.find((p) => p.id === tab) : undefined
	const tabs =
		state.circuit && circuitPanels.length > 0 ? (
			<div className="inspector-tabs-bar">
				<InspectorTabs tabs={[{ id: 'properties', label: t('properties') }, ...circuitPanels]} selected={panel?.id ?? 'properties'} onSelect={setTab} />
				{closeButton}
			</div>
		) : closeButton ? (
			<div className="inspector-tabs-bar inspector-tabs-bar-only-close">{closeButton}</div>
		) : null

	if (panel) {
		const Panel = panel.component
		return (
			<aside className="inspector" aria-label={t('inspector')}>
				{tabs}
				{/* The panels' sections are h3, like the properties' under the circuit's h2 */}
				<h2 className="sr-only">{panel.label}</h2>
				<ErrorBoundary key={`${panel.id}:${state.circuit?.uuid}`} label={t('panel', panel.label)}>
					<Panel state={state} />
				</ErrorBoundary>
			</aside>
		)
	}

	return <PropertiesInspector state={state} tabs={tabs} />
}

const TAB_GAP = 8
const TABS_PADDING = 20

/**
 * The inspector's tabs. Shows all tabs when they fit; otherwise keeps the leading tabs stable and moves
 * overflow tabs into a "More" menu, swapping only the last visible slot when a tab from "More" is chosen.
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
			const total = (list: number[]) => (list.length === 0 ? 0 : list.reduce((sum, w) => sum + w + TAB_GAP, -TAB_GAP))
			let shown = tabs.map((t) => t.id)
			if (total(widths) > available) {
				// Compute the stable prefix of tabs that fit alongside the "More" button
				const base: number[] = []
				for (let i = 0; i < tabs.length; i++) {
					if (base.length === 0 || total([...base, i].map((k) => widths[k])) + TAB_GAP + moreWidth <= available) {
						base.push(i)
					} else {
						break
					}
				}
				const selectedIdx = tabs.findIndex((t) => t.id === selected)
				let kept = base
				if (selectedIdx >= 0 && !base.includes(selectedIdx)) {
					// Swap only the last visible slot for the selected overflow tab (dropping more only if strictly needed)
					kept = base.length > 1 ? [...base.slice(0, -1), selectedIdx] : [selectedIdx]
					while (kept.length > 1 && total(kept.map((k) => widths[k])) + TAB_GAP + moreWidth > available) {
						// Drop the last non-selected tab so leading tabs (e.g. Properties) remain stable
						kept.splice(kept.length - 2, 1)
					}
				}
				shown = kept.map((i) => tabs[i].id)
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
	const byId = new Map(tabs.map((t) => [t.id, t]))
	const visibleTabs = visible.map((id) => byId.get(id)).filter((t): t is { id: string; label: string } => !!t)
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
		<div className="tabs inspector-tabs" ref={row}>
			{/* Only tabs in the tab list; the "More" menu button is next to it */}
			<div className="inspector-tab-list" role="tablist">
				{visibleTabs.map(tab)}
			</div>
			{hidden.length > 0 && (
				<MenuButton
					className="inspector-more"
					title={t('morePanels')}
					align="right"
					entries={() => hidden.map((t): MenuEntry => ({ label: t.label, onSelect: () => onSelect(t.id) }))}
				>
					{t('more')} <ChevronDown size={13} />
				</MenuButton>
			)}
			<div className="tabs-measure" ref={measure} aria-hidden="true">
				<span className="inspector-more">
					{t('more')} <ChevronDown size={13} />
				</span>
				{tabs.map((t) => (
					<span key={t.id}>{t.label}</span>
				))}
			</div>
		</div>
	)
}

function PropertiesInspector({ state, tabs }: { state: EditorState; tabs: React.ReactNode }) {
	const properties = useEngine(() => engine.properties)
	const sheet = state.circuit ? properties : null

	if (!sheet) {
		const createQuickCircuit = () => {
			const existing = itemNames('circuit')
			const base = t('defaultCircuitName')
			let name = base
			if (existing.includes(name)) {
				let i = 2
				while (existing.includes(`${base} ${i}`)) i++
				name = `${base} ${i}`
			}
			engine.createCircuit(name, 'digital')
		}
		return (
			<aside className="inspector" aria-label={t('inspector')}>
				{tabs}
				<div className="inspector-empty">
					{!state.circuit && state.project ? (
						<div className="inspector-empty-state">
							<strong>{t('noCircuitOpen')}</strong>
							<span>{t('chooseCircuit')}</span>
							{state.mode === 'edit' && (
								<button type="button" className="btn btn-sm" onClick={createQuickCircuit}>
									<Plus size={14} /> {t('newCircuit')}
								</button>
							)}
						</div>
					) : (
						t('selectComponent')
					)}
				</div>
			</aside>
		)
	}

	const editable = sheet.editable && state.mode === 'edit'
	const isSymbol = state.view === 'symbol'
	const isWire = !sheet.isCircuit && state.selectionCount === 1 && sheet.properties.some((p) => p.key === 'layout.type' || p.key === 'netView.style')
	const groups = new Map<string, PropertyDescriptor[]>()
	// The component ID is shown in the header; hide internal modelId and put other read-only details last in their group
	const ordered = sheet.properties
		.filter((p) => p.key !== 'id' && p.key !== 'modelId')
		.sort((a, b) => Number(a.type === 'readonly') - Number(b.type === 'readonly'))
	for (const p of ordered) {
		if (!groups.has(p.group)) groups.set(p.group, [])
		groups.get(p.group)!.push(p)
	}
	const beanKey = `${sheet.title}|${sheet.subtitle}|${state.view}`
	const headerKind = sheet.isCircuit
		? t(isSymbol ? 'kindSymbol' : 'kindCircuit')
		: t(state.selectionCount > 1 ? 'kindSelection' : isWire ? 'kindWire' : 'kindComponent')
	const headerTitle =
		sheet.isCircuit && isSymbol
			? state.circuit?.name || sheet.title
			: sheet.title
	const emptyMessage = sheet.isCircuit
		? isSymbol
			? t('selectShapeOrPin')
			: t('selectComponent')
		: state.selectionCount > 1
			? t('noCommonProperties')
			: isWire
				? t('wireNoProperties')
				: t('itemNoProperties')

	return (
		<aside className="inspector" aria-label={t('inspector')}>
			{tabs}
			<header className="inspector-header">
				<div className="inspector-kind">{headerKind}</div>
				<h2 className="truncate" title={headerTitle}>
					{headerTitle}
				</h2>
				{sheet.subtitle && <span className="inspector-sub">{sheet.subtitle}</span>}
			</header>
			<div className="panel-scroll inspector-body">
				{state.mode === 'simulate' && <div className="hint">{t('stopSimulation')}</div>}
				{state.mode === 'edit' && state.breadcrumbs.length > 1 && (
					<div className="hint">{t('subCircuitReadOnly')}</div>
				)}
				{isSymbol && state.missingPins.length > 0 && <MissingPins names={state.missingPins} editable={state.mode === 'edit'} />}
				{ordered.length === 0 && <div className="empty-small">{emptyMessage}</div>}
				{[...groups].map(([group, props]) => {
					// The fields of a group share one layout, so labels and controls line up
					const stacked = props.some(needsStacking)
					return (
						<section key={group} className="prop-group">
							<h3>{groupLabel(group)}</h3>
							{props.map((p) => (
								<PropertyRow key={`${beanKey}|${p.key}`} property={p} editable={editable} isCircuit={sheet.isCircuit} stacked={stacked} />
							))}
						</section>
					)
				})}
				{sheet.isCircuit && (isSymbol ? <SymbolHelp manual={state.symbolManual && state.mode === 'edit' && editable} /> : <CircuitHelp />)}
			</div>
		</aside>
	)
}

function CircuitHelp() {
	const wiring = wiringHints(useConnectMethod())
	return (
		<section className="prop-group tips">
			<h3>{t('tips')}</h3>
			<ul>
				<li>{wiring.connect}</li>
				<li>{wiring.branch}</li>
				<li>{t('tipInputsOutputs')}</li>
				<li>{t('tipSelect')}</li>
			</ul>
		</section>
	)
}

/** Inputs and outputs without a pin on an edited symbol, which can't be connected until they get one. */
function MissingPins({ names, editable }: { names: string[]; editable: boolean }) {
	return (
		<div className="hint missing-pins">
			<span>
				{names.length === 1 ? t('missingPin') : t('missingPins')}
				<strong>{names.join(', ')}</strong>
			</span>
			{editable && (
				<button type="button" className="btn btn-sm" onClick={() => void engine.api.addMissingSymbolPins()}>
					<Plus size={14} /> {names.length === 1 ? t('addPin') : t('addPins')}
				</button>
			)}
		</div>
	)
}

/** Replaces the hand-edited symbol by a generated one, after asking. */
async function resetSymbol() {
	const ok = await dialogs.confirm({
		title: t('resetSymbol'),
		message: t('resetSymbolMessage'),
		confirmLabel: t('resetSymbol'),
		danger: true,
	})
	if (ok) void engine.api.resetSymbol()
}

function SymbolHelp({ manual }: { manual: boolean }) {
	return (
		<section className="prop-group tips">
			{manual && (
				<div className="symbol-reset">
					<span className="subtle">{t('editedByHand')}</span>
					<button type="button" className="btn btn-sm" onClick={() => void resetSymbol()}>
						{t('resetSymbol')}
					</button>
				</div>
			)}
			<h3>{t('tips')}</h3>
			<ul>
				<li>{t('tipDrawingTools')}</li>
				<li>{t('tipDragPins')}</li>
				<li>{t('tipSelectShape')}</li>
				<li>{t('tipSwitchBack')}</li>
			</ul>
		</section>
	)
}

const isBoolean = (p: PropertyDescriptor) => p.type === 'boolean' || (p.type === 'readonly' && typeof p.value === 'boolean')

/**
 * Whether [p] needs its label above the control: a label too long for two lines beside it, or choices too long for
 * the narrow control. Multi-line fields are always below their label, without changing their group's layout.
 */
const needsStacking = (p: PropertyDescriptor) =>
	(!!p.choices && (p.type === 'choice' || p.type === 'color') && p.choices.some((c) => c.label.length > 24)) ||
	(!isBoolean(p) && p.type !== 'multiline' && p.label.length > 32)

function PropertyRow({
	property: p,
	editable,
	isCircuit,
	stacked,
}: {
	property: PropertyDescriptor
	editable: boolean
	isCircuit: boolean
	/** Label above the control, like the other fields of its group (switches always stay in one row) */
	stacked: boolean
}) {
	const readOnly = !editable || p.type === 'readonly'
	const isBool = isBoolean(p)
	const isChoice = (p.type === 'choice' || p.type === 'color') && !!p.choices
	const id = `prop-${p.key}`
	const control = (() => {
		if (isBool) {
			return (
				<label className="switch">
					<input
						id={id}
						ref={(el) => {
							if (el) el.indeterminate = !!p.mixed
						}}
						type="checkbox"
						checked={p.value === true}
						disabled={readOnly}
						onChange={(e) => engine.setProperty(p.key, e.target.checked)}
					/>
					<span className="switch-track" />
				</label>
			)
		}
		if (isChoice && p.choices) {
			const selectedChoice = p.choices.find((c) => c.id === p.value)
			return (
				<div className="select-wrap">
					{p.type === 'color' && <ColorDot choice={selectedChoice} />}
					<select
						id={id}
						className="input select"
						value={p.mixed ? MIXED : p.value === null ? '' : String(p.value)}
						title={selectedChoice?.label}
						disabled={readOnly}
						onChange={(e) => engine.setProperty(p.key, e.target.value)}
					>
						{p.mixed ? (
							<option value={MIXED} disabled>
								{t('mixed')}
							</option>
						) : (
							p.value === null && !p.choices.some((c) => c.id === '') && <option value="">{t('default')}</option>
						)}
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
			const text = String(p.value ?? '—')
			return <div className="prop-static">{text}</div>
		}
		return <TextField id={id} property={p} readOnly={readOnly} isCircuit={isCircuit} />
	})()

	return (
		<div className={`prop-row${(stacked || p.type === 'multiline') && !isBool ? ' stacked' : ''}${isBool ? ' inline' : ''}`}>
			<label htmlFor={id} className="prop-label" title={p.label}>
				{p.label}
			</label>
			<div className="prop-control">{control}</div>
		</div>
	)
}

/** The value of a choice whose selected items have different values. */
const MIXED = '\u0000mixed'

function ColorDot({ choice }: { choice?: PropertyChoice }) {
	return <span className="color-dot" style={{ background: choice?.color ?? 'transparent' }} />
}

const MAX_LOCATION = 50_000

/** A text or number field that commits on blur or Enter, and reverts on Escape. */
function TextField({ id, property: p, readOnly, isCircuit }: { id: string; property: PropertyDescriptor; readOnly: boolean; isCircuit: boolean }) {
	const external = p.value === null || p.value === undefined ? '' : String(p.value)
	const [value, setValue] = useState(external)
	const [focused, setFocused] = useState(false)
	const reverting = useRef(false)
	const input = useRef<HTMLInputElement | null>(null)
	useEffect(() => {
		if (!focused) setValue(external)
	}, [external, focused])
	// Typed text is committed when leaving the field, and before the page is closed or hidden (see Engine.setDraft)
	const committed = useRef<string | null>(null)
	useEffect(() => {
		committed.current = null
	}, [external])
	const commitRef = useRef(() => {})
	const dirty = focused && value !== external && value !== committed.current
	useEffect(() => {
		if (!dirty) return
		const owner = {}
		engine.setDraft(owner, () => {
			commitRef.current()
			engine.setDraft(owner, null)
		})
		return () => engine.setDraft(owner, null)
	}, [dirty])

	// The names of the other tunnels, for a tunnel's name (loaded when the field is focused)
	const [tunnelNames, setTunnelNames] = useState<string[] | null>(null)
	const isTunnelName = p.key === 'tunnelName' && !readOnly
	const [activeSuggestion, setActiveSuggestion] = useState(-1)
	const [suggestionsClosed, setSuggestionsClosed] = useState(false)
	useEffect(() => {
		if (focused) setSuggestionsClosed(false)
		setActiveSuggestion(-1)
	}, [focused])
	useEffect(() => {
		if (!isTunnelName || !focused) return
		let cancelled = false
		void engine.api.analysis.tunnelNames().then((json) => !cancelled && setTunnelNames(JSON.parse(json) as string[]))
		return () => {
			cancelled = true
		}
	}, [isTunnelName, focused])
	const numeric = p.type === 'integer' || p.type === 'number'
	// Bounds beyond JS's exact integers are the 64-bit limits, shown as unbounded
	const bound = (b: number | null, infinite: string) => (b === null || Math.abs(b) > Number.MAX_SAFE_INTEGER ? infinite : b)
	const rangeText = () => t('enterBetween', String(bound(p.min, '−∞')), String(bound(p.max, '∞')))
	const reject = (message: string) => {
		setValue(external)
		engine.message('warning', p.label, message)
	}
	const commit = () => {
		if (reverting.current) {
			reverting.current = false
			setValue(external)
			return
		}
		if (value === external || value === committed.current) return
		const setProperty = (key: string, v: unknown) => {
			committed.current = value
			engine.setProperty(key, v)
		}
		const trimmed = value.trim()
		// A number field reads as empty while its text isn't a number (e.g. "1e"), which must not clear the value
		if (numeric && p.optional && trimmed === '' && !input.current?.validity.badInput) {
			setProperty(p.key, null)
			return
		}
		if (numeric) {
			const n = Number(trimmed)
			if (trimmed === '' || !Number.isFinite(n) || (p.type === 'integer' && !Number.isInteger(n))) {
				reject(p.type === 'integer' ? t('enterWholeNumber') : t('enterNumber'))
				return
			}
			if ((p.min !== null && n < p.min) || (p.max !== null && n > p.max) || (p.type === 'integer' && !Number.isSafeInteger(n))) {
				reject(rangeText())
				return
			}
			setProperty(p.key, n)
			return
		}
		if (p.key === 'location') {
			const parts = value.split(',')
			if (parts.length !== 2) {
				reject(t('enterCoordinates'))
				return
			}
			const x = Number(parts[0].trim())
			const y = Number(parts[1].trim())
			if (parts[0].trim() === '' || parts[1].trim() === '' || !Number.isFinite(x) || !Number.isFinite(y)) {
				reject(t('enterCoordinates'))
				return
			}
			if (Math.abs(x) > MAX_LOCATION || Math.abs(y) > MAX_LOCATION) {
				reject(t('coordinatesBetween', MAX_LOCATION))
				return
			}
			setProperty(p.key, value)
			return
		}
		if (p.type === 'text' && (p.min !== null || p.max !== null) && !trimmed.startsWith('=')) {
			// Whole numbers entered as text are 64-bit in the engine, so they're compared exactly, not as JS numbers
			if (!/^[+-]?\d+$/.test(trimmed)) {
				reject(t('enterWholeNumber'))
				return
			}
			const n = BigInt(trimmed)
			const minBound = p.min !== null && Number.isSafeInteger(p.min) ? BigInt(p.min) : null
			const maxBound = p.max !== null && Number.isSafeInteger(p.max) ? BigInt(p.max) : null
			const longRange = n < -(2n ** 63n) || n >= 2n ** 63n
			if ((minBound !== null && n < minBound) || (maxBound !== null && n > maxBound) || longRange) {
				reject(rangeText())
				return
			}
		}
		if (isCircuit && p.key === 'translatableName') {
			if (!trimmed) {
				reject(t('enterName'))
				return
			}
			if (trimmed !== external.trim() && itemNames('circuit').includes(trimmed)) {
				reject(t('itemExists'))
				return
			}
		}
		setProperty(p.key, value)
	}
	commitRef.current = commit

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
				placeholder={p.mixed ? t('mixed') : undefined}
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
	// Tunnels connect by name, so a typo silently splits the net: suggest the other names in use (a combobox) and point
	// out new names, or a name in use with other capitals
	const typed = value.trim()
	const suggestions =
		tunnelNames && focused && !suggestionsClosed
			? tunnelNames.filter((n) => n !== external && n !== typed && n.toLowerCase().includes(typed.toLowerCase()))
			: []
	const pick = (name: string) => {
		setValue(name)
		setSuggestionsClosed(true)
		// Commits once the picked name is rendered
		requestAnimationFrame(() => input.current?.blur())
	}
	const listId = `${id}-names`
	const field = (
		<input
			{...common}
			ref={input}
			role={tunnelNames ? 'combobox' : undefined}
			aria-autocomplete={tunnelNames ? 'list' : undefined}
			aria-expanded={tunnelNames ? suggestions.length > 0 : undefined}
			aria-controls={suggestions.length > 0 ? listId : undefined}
			aria-activedescendant={suggestions[activeSuggestion] ? `${listId}-${activeSuggestion}` : undefined}
			autoComplete={tunnelNames ? 'off' : undefined}
			type={numeric ? 'number' : 'text'}
			min={p.min ?? undefined}
			max={p.max ?? undefined}
			step={p.type === 'integer' ? 1 : 'any'}
			placeholder={p.mixed ? t('mixed') : numeric && p.optional ? t('none') : undefined}
			inputMode={numeric ? 'decimal' : undefined}
			onChange={(e) => {
				setValue(e.target.value)
				setSuggestionsClosed(false)
				setActiveSuggestion(-1)
			}}
			onKeyDown={(e) => {
				if (suggestions.length > 0 && (e.key === 'ArrowDown' || e.key === 'ArrowUp')) {
					e.preventDefault()
					const n = suggestions.length
					setActiveSuggestion(e.key === 'ArrowDown' ? (activeSuggestion + 1) % n : activeSuggestion <= 0 ? n - 1 : activeSuggestion - 1)
					return
				}
				if (e.key === 'Enter' && suggestions[activeSuggestion]) {
					e.preventDefault()
					pick(suggestions[activeSuggestion])
					return
				}
				if (e.key === 'Escape' && suggestions.length > 0) {
					setSuggestionsClosed(true)
					return
				}
				if (e.key === 'Enter') (e.target as HTMLInputElement).blur()
				if (e.key === 'Escape') {
					reverting.current = true
					;(e.target as HTMLInputElement).blur()
				}
			}}
		/>
	)
	if (!tunnelNames) return field
	const isNew = focused && typed !== '' && typed !== external && !tunnelNames.includes(typed)
	const sameButCase = isNew ? tunnelNames.find((n) => n.toLowerCase() === typed.toLowerCase()) : undefined
	return (
		<div className="combobox">
			{field}
			{suggestions.length > 0 && (
				<ul className="combobox-list" id={listId} role="listbox" aria-label={t('tunnelNamesInUse')}>
					{suggestions.map((n, i) => (
						<li
							key={n}
							id={`${listId}-${i}`}
							role="option"
							aria-selected={i === activeSuggestion}
							className={i === activeSuggestion ? 'active' : undefined}
							// Keeps the focus in the field, which commits on blur
							onPointerDown={(e) => e.preventDefault()}
							onClick={() => pick(n)}
						>
							{n}
						</li>
					))}
				</ul>
			)}
			{sameButCase ? (
				<div className="prop-hint">
					{t('tunnelNameCase')}{' '}
					<button type="button" className="link-btn" onPointerDown={(e) => e.preventDefault()} onClick={() => pick(sameButCase)}>
						{sameButCase}
					</button>
					?
				</div>
			) : (
				isNew && <div className="prop-hint">{t('newTunnelName')}</div>
			)}
		</div>
	)
}
