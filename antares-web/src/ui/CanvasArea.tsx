import { type FocusEvent, type KeyboardEvent, type MutableRefObject, useCallback, useEffect, useRef, useState } from 'react'
import { ChevronDown, ChevronLeft, ChevronRight, Maximize, Minus, Pause, Play, Plus, RotateCcw, SkipForward, Square } from 'lucide-react'
import { DRAG_TYPE_PREFIX, engine } from '../core/engine'
import { remeasureCanvases } from '../core/canvasHost'
import type { EditorState } from '../core/types'
import { bottomPanel } from './features/analysis/store'
import { command } from './commands'
import { formatShortcut, isTouch, useEngine } from './hooks'
import { useEngineCanvas } from './engineCanvas'
import { focusActiveCanvas, Menu, MenuButton, type MenuEntry } from './Menu'
import { SideViews } from './SideViews'
import { wiringHints } from './wiring'
import { useConnectMethod } from './preferenceStore'
import { canvasContextActions, canvasOverlays, canvasTopItems, documentEditors } from './features/registry'
import { documentationMenuEntries } from './features/docs'
import { memoryContentsEntryAt, memoryMenuEntries } from './features/memory'
import { selectionHelpEntries } from './features/help'
import { ErrorBoundary } from './ErrorBoundary'
import { useInlineTextEditor } from './InlineTextEditor'
import { simulationApi, useSimulationState } from './features/simulation/api'
import { dialogs } from './Dialogs'
import { MIN_SPEED, speedMeta, speedTooltip } from './features/simulation'
import { t } from '../i18n/en/canvas'
import { t as menus } from '../i18n/en/menus'
import { formatNumber, formatPercent } from '../i18n'
import { showToast } from './Toasts'

/**
 * Plays a short zoom-in transition on the canvas when entering a sub-circuit, and a zoom-out when leaving it, instead
 * of the desktop's slow animated dive. The editor itself switches instantly.
 */
function useDiveTransition(canvas: MutableRefObject<HTMLCanvasElement | null>, depth: number) {
	const previous = useRef(depth)
	useEffect(() => {
		const from = previous.current
		previous.current = depth
		const element = canvas.current
		if (!element || from === depth) return
		element.classList.remove('dive-in', 'dive-out')
		void element.offsetWidth // restarts the animation
		element.classList.add(depth > from ? 'dive-in' : 'dive-out')
	}, [canvas, depth])
}

/** Controls floating over the canvas that zooming to fit keeps the circuit clear of, and the space kept to them */
const INSET_OVERLAYS = { top: '.canvas-top', left: '.tools-overlay' }
const INSET_MARGIN = 8

/** CSS pixels at the top and left of [area] covered by the [INSET_OVERLAYS]. */
function overlayInsets(area: HTMLElement): { top: number; left: number } {
	const bounds = area.getBoundingClientRect()
	const edge = (selector: string, side: 'bottom' | 'right') => {
		const overlay = area.querySelector(`:scope > ${selector}`)
		if (!overlay) return 0
		const rect = overlay.getBoundingClientRect()
		// A single button (the phone's collapsed drawing tools) may cover content; a strip of tools takes a column
		if (side === 'right' && rect.height < 2 * rect.width) return 0
		return Math.max(0, (side === 'bottom' ? rect.bottom - bounds.top : rect.right - bounds.left) + INSET_MARGIN)
	}
	return { top: edge(INSET_OVERLAYS.top, 'bottom'), left: edge(INSET_OVERLAYS.left, 'right') }
}

/** Returns a ref for the canvas area that re-measures the canvases whenever the inset overlays appear, go or resize. */
function useOverlayInsets(area: MutableRefObject<HTMLElement | null>) {
	const cleanup = useRef<(() => void) | null>(null)
	return useCallback((element: HTMLElement | null) => {
		cleanup.current?.()
		cleanup.current = null
		area.current = element
		if (!element) return
		const resizes = new ResizeObserver(remeasureCanvases)
		const observeOverlays = () => {
			resizes.disconnect()
			for (const selector of Object.values(INSET_OVERLAYS)) {
				const overlay = element.querySelector(`:scope > ${selector}`)
				if (overlay) resizes.observe(overlay)
			}
			remeasureCanvases()
		}
		const children = new MutationObserver(observeOverlays)
		children.observe(element, { childList: true })
		observeOverlays()
		cleanup.current = () => {
			children.disconnect()
			resizes.disconnect()
		}
	}, [area])
}

/**
 * The state shown in the simulation bar: a short [label] (the bar keeps its width, see .sim-run-label), the [count]
 * of clock cycles left that narrow bars show instead, and the full text with an explanation for its tooltip.
 */
function runState(state: EditorState): { label: string; count?: number; title?: string } {
	const reason = state.pauseReason
	if (state.stepping) {
		if (state.stepTarget === 'breakpoint') return { label: t('runningToBreakpoint'), title: t('runningToBreakpointTitle') }
		if (state.stepTarget === 'edge') return { label: t('stepping'), title: t('steppingTitle') }
		const cycles = state.stepCyclesLeft
		if (cycles > 1) return { label: t('cyclesLeft', cycles), count: cycles, title: t('steppingCycles', cycles) }
		return { label: t('stepping'), title: t('steppingCycleTitle') }
	}
	if (!state.paused) return { label: t('running') }
	if (state.inBreakpoint || reason?.kind === 'breakpoint') return { label: t('atBreakpoint'), title: t('atBreakpointTitle') }
	if (reason?.kind === 'issue') return { label: t('pausedOn', reason.text), title: `${t('pausedOn', reason.text)}. ${t('pausedOnIssueTitle')}` }
	if (reason?.kind === 'error') return { label: t('pausedInternalError'), title: t('pausedInternalErrorTitle') }
	if (reason?.kind === 'settled') return { label: t('pausedSettled'), title: t('pausedSettledTitle') }
	if (reason?.kind === 'step') {
		// At Slow, simulated time crawls while each change animates, so a step rarely gets to a clock edge
		const title = state.speedCategory === 'Explore' ? t('pausedNoEdgeSlowTitle') : t('pausedStepTitle', reason.text)
		return { label: t('pausedNoEdge'), title }
	}
	if (reason) return { label: t('paused'), title: t('pausedStepTitle', reason.text) }
	return { label: t('paused') }
}

/** The most clock cycles one step runs (see the Kotlin `AntaresWebEditor.MAX_STEP_CYCLES`). */
const MAX_STEP_CYCLES = 1_000_000
const RUN_CYCLES_KEY = 'antares.runCycles'

/** Asks how many clock cycles to run, remembering the number, and runs them. */
async function runCycles() {
	let initial = '10'
	try {
		initial = localStorage.getItem(RUN_CYCLES_KEY) ?? initial
	} catch {
		// Storage unavailable
	}
	const valid = (v: string) => /^\d+$/.test(v.trim()) && Number(v) >= 1 && Number(v) <= MAX_STEP_CYCLES
	const value = await dialogs.prompt({
		title: t('runCyclesTitle'),
		label: t('runCyclesLabel'),
		initial,
		confirmLabel: t('runCyclesConfirm'),
		validate: (v) => (valid(v) ? null : t('runCyclesInvalid', MAX_STEP_CYCLES)),
	})
	if (!value || !valid(value)) return
	const cycles = Number(value.trim())
	try {
		localStorage.setItem(RUN_CYCLES_KEY, String(cycles))
	} catch {
		// Storage unavailable
	}
	engine.step('cycle', cycles)
}

/** The other ways to step, next to the step button. */
const stepMenu = (): MenuEntry[] => [
	{ label: t('stepCycle'), shortcut: 'Mod+.', onSelect: () => engine.step('cycle') },
	{ label: t('stepEdge'), onSelect: () => engine.step('edge') },
	'separator',
	{ label: t('runCycles'), onSelect: () => void runCycles() },
	{ label: t('runToBreakpoint'), onSelect: runToBreakpoint },
]

/** Runs to the next breakpoint, or explains that there is none to stop at (it would run forever). */
function runToBreakpoint() {
	const sim = simulationApi.current()
	if (sim && !sim.breakpointParts && !sim.options.softBreakpoints.checked && !sim.options.scenarioBreakpoints.checked) {
		showToast({ text: t('noBreakpoints') })
		return
	}
	engine.step('breakpoint')
}

/** When Shift+Tab was last pressed, to know that the focus came back to the canvas from the controls after it. */
let shiftTabAt = -Infinity
window.addEventListener('keydown', (e) => e.key === 'Tab' && e.shiftKey && (shiftTabAt = performance.now()), true)

/** What a screen reader says about the state of a part (see `SimulationState.parts`). */
function partStateText(state: string | null): string | null {
	if (state === 'on') return t('partOn')
	if (state === 'off') return t('partOff')
	return state === null ? null : t('partValue', state)
}

/**
 * Operates the interactive parts of the simulated circuit from the keyboard: Tab and Shift+Tab go through them
 * (leaving the canvas after the last one, or before the first, and coming back with Shift+Tab to the last one),
 * Space presses the focused one like Enter does. Returns the handlers for the circuit canvas and what a screen reader
 * announces: the focused part with its state, and then each change of its state.
 */
function usePartKeyboard(simulating: boolean) {
	const sim = useSimulationState()
	const parts = simulating ? sim?.parts : undefined
	// The engine reports a newly focused part a moment later; until then, the one focused here counts
	const focused = useRef(-1)
	const canvas = useRef<HTMLCanvasElement | null>(null)
	// Marks the canvas, so that it hands Space to the focused part instead of the engine (see canvasHost)
	const setFocused = (index: number) => {
		focused.current = index
		if (index >= 0) canvas.current?.setAttribute('data-part-focus', '')
		else canvas.current?.removeAttribute('data-part-focus')
	}
	useEffect(() => setFocused(parts?.focused ?? -1), [parts?.focused])
	const spaceDown = useRef(false)
	// Lets go of a part pressed with Space, also when the focus moves on before Space is released
	const release = () => {
		if (!spaceDown.current) return
		spaceDown.current = false
		void simulationApi.operatePart(false)
	}

	const onKeyDown = (e: KeyboardEvent<HTMLCanvasElement>) => {
		canvas.current = e.currentTarget
		if (!parts || parts.count === 0 || e.metaKey || e.ctrlKey || e.altKey) return
		if (e.key === 'Tab') {
			release()
			if (e.shiftKey && focused.current < 0) return
			const next = focused.current + (e.shiftKey ? -1 : 1)
			if (next < parts.count) e.preventDefault()
			setFocused(next < parts.count ? next : -1)
			void simulationApi.focusPart(focused.current)
		} else if (e.key === ' ' && focused.current >= 0 && !e.repeat) {
			spaceDown.current = true
			void simulationApi.operatePart(true)
		}
	}
	const onKeyUp = (e: KeyboardEvent<HTMLCanvasElement>) => {
		if (e.key === ' ') release()
	}
	const onFocus = (e: FocusEvent<HTMLCanvasElement>) => {
		canvas.current = e.currentTarget
		const from = e.relatedTarget
		const back = from instanceof Node && e.currentTarget.compareDocumentPosition(from) & Node.DOCUMENT_POSITION_FOLLOWING
		if (!parts || parts.count === 0 || !back || performance.now() - shiftTabAt > 100) return
		setFocused(parts.count - 1)
		void simulationApi.focusPart(parts.count - 1)
	}

	const [announcement, setAnnouncement] = useState('')
	const announced = useRef<{ index: number; state: string | null }>({ index: -1, state: null })
	useEffect(() => {
		const index = parts?.focused ?? -1
		const previous = announced.current
		announced.current = { index, state: parts?.state ?? null }
		if (index < 0 || !parts?.label) {
			setAnnouncement('')
			return
		}
		const state = partStateText(parts.state)
		if (index !== previous.index) {
			setAnnouncement(t('partFocused', state ? `${parts.label}, ${state}` : parts.label, index + 1, parts.count))
		} else if (state && parts.state !== previous.state) {
			setAnnouncement(t('partChanged', parts.label, state))
		}
	}, [parts?.focused, parts?.label, parts?.state, parts?.count])
	return { onKeyDown, onKeyUp, onFocus, onBlur: release, announcement }
}

/** Turns off the soft and scenario breakpoints that are on, then resumes. */
async function continueWithoutBreakpoints() {
	const options = simulationApi.current()?.options
	for (const id of ['softBreakpoints', 'scenarioBreakpoints'] as const) {
		if (options?.[id].checked) await simulationApi.toggle(id)
	}
	engine.togglePause()
}

/**
 * What a context menu is for (see `AntaresWebEditor.selectForContextMenu`): the selection, the empty canvas, or while
 * simulating a sub-circuit or anything else.
 */
type MenuTarget = 'component' | 'canvas' | 'subCircuit' | 'memory' | 'simulation'

interface ContextMenuAt {
	/** Where it opened on the page */
	x: number
	y: number
	/** ... and on the canvas (CSS pixels), if it opened there */
	canvas: { x: number; y: number } | null
	target: MenuTarget
}

export function CanvasArea({ state }: { state: EditorState }) {
	const [menu, setMenu] = useState<ContextMenuAt | null>(null)
	const [dragOver, setDragOver] = useState(false)
	// A cancelled drag ends without a dragleave or drop on the canvas area
	useEffect(() => {
		if (!dragOver) return
		const end = () => setDragOver(false)
		document.addEventListener('dragend', end, true)
		return () => document.removeEventListener('dragend', end, true)
	}, [dragOver])
	// Palette items can be dropped while editing; the editor checks the rest (e.g. read-only sub-circuits)
	const acceptDrop = (types: string[]) => engine.state.mode === 'edit' && types.some((t) => t.startsWith(DRAG_TYPE_PREFIX))
	const area = useRef<HTMLElement | null>(null)
	const areaRef = useOverlayInsets(area)
	const insets = () => (area.current ? overlayInsets(area.current) : { top: 0, left: 0 })
	const bindCircuitCanvas = useEngineCanvas('bindCanvas', [], { acceptDrop, insets })
	const circuitElement = useRef<HTMLCanvasElement | null>(null)
	const circuitCanvas = useCallback(
		(canvas: HTMLCanvasElement | null) => {
			circuitElement.current = canvas
			bindCircuitCanvas(canvas)
		},
		[bindCircuitCanvas],
	)
	useDiveTransition(circuitElement, state.breadcrumbs.length)
	const textEditor = useInlineTextEditor(state)
	const symbolCanvas = useEngineCanvas('bindSymbolCanvas', [], { insets })

	const DocumentEditor = state.document ? documentEditors[state.document.kind] : undefined
	const documentShown = state.document !== null
	const symbol = state.view === 'symbol'
	const simulating = state.mode === 'simulate'
	const inSubCircuit = state.breadcrumbs.length > 1
	const wiring = wiringHints(useConnectMethod())
	const run = runState(state)
	const partKeys = usePartKeyboard(simulating && !symbol && !documentShown)

	// A pause on an issue shows the issue, like a failed start shows the design errors
	const issuePause = state.paused && state.pauseReason?.kind === 'issue' ? state.pauseReason.text : null
	useEffect(() => {
		if (issuePause) bottomPanel.show('issues')
	}, [issuePause])

	const contextMenu = ({ target, canvas }: ContextMenuAt): MenuEntry[] => {
		const entry = (id: string, label?: string): MenuEntry => {
			const c = command(id)
			return { label: label ?? c.label, shortcut: c.shortcut, disabled: !c.enabled(state), onSelect: c.run }
		}
		if (simulating) {
			// What the pointer is on first (open the sub-circuit, edit the memory), then the simulation with state-aware labels
			const part: MenuEntry[] =
				target === 'subCircuit' && canvas
					? [
							{ label: t('openCircuit'), onSelect: () => void engine.api.openSubCircuitAt(canvas.x, canvas.y, false) },
							{ label: t('openInSeparateView'), onSelect: () => void engine.api.openSubCircuitAt(canvas.x, canvas.y, true) },
						]
					: target === 'memory' && canvas
						? [memoryContentsEntryAt(canvas.x, canvas.y)]
						: []
			return [
				...(part.length > 0 ? [...part, 'separator' as const] : []),
				entry('pause', menus(state.paused ? 'resume' : 'pauseSimulation')),
				entry('step'),
				entry('simulate', menus('stopSimulation')),
				'separator',
				entry('zoomFit'),
			]
		}
		if (target === 'canvas') {
			const paste = command('paste')
			return [
				{
					label: canvas ? t('pasteHere') : paste.label,
					shortcut: paste.shortcut,
					disabled: !paste.enabled(state),
					onSelect: () => (canvas ? void engine.api.pasteAt(canvas.x, canvas.y) : paste.run()),
				},
				entry('selectAll'),
				'separator',
				entry('zoomFit'),
				entry('zoomNormal'),
			]
		}
		// What opens the part first, then the clipboard, then arranging; rarer groups open in place (see tools)
		return [
			...memoryMenuEntries(),
			...documentationMenuEntries(),
			...(state.canOpenInSideView
				? ([{ label: t('openInSeparateView'), onSelect: () => void engine.api.openInSideView() }] as MenuEntry[])
				: []),
			...selectionHelpEntries(),
			'separator',
			// Touch menus stay short: Duplicate covers copying a part there
			...(isTouch ? [] : [entry('cut'), entry('copy'), entry('paste')]),
			entry('duplicate'),
			entry('delete'),
			'separator',
			entry('rotateRight'),
			entry('rotateLeft'),
			...canvasContextActions.flatMap((a): MenuEntry[] => {
				const entries = a.entries(state)
				return entries.length > 0 ? ['separator', ...entries] : []
			}),
		]
	}

	// Shift+F10 or the context menu key opens the menu for the selection (or the canvas) without selecting anything
	const keyboardMenu = useRef(0)
	const openMenuFromKeyboard = (e: KeyboardEvent<HTMLCanvasElement>) => {
		if (!(e.key === 'ContextMenu' || (e.key === 'F10' && e.shiftKey)) || !state.circuit) return
		e.preventDefault()
		keyboardMenu.current = performance.now()
		const r = e.currentTarget.getBoundingClientRect()
		const target: MenuTarget = simulating ? 'simulation' : state.selectionCount > 0 ? 'component' : 'canvas'
		setMenu({ x: r.left + r.width / 2, y: r.top + r.height / 3, canvas: null, target })
	}

	return (
		<main
			ref={areaRef}
			id="editor"
			tabIndex={-1}
			className={`canvas-area${simulating ? ' simulating' : ''}${dragOver ? ' drag-over' : ''}${state.sideViews.length > 0 && !documentShown ? ' has-side' : ''}`}
			onContextMenu={(e) => {
				if (!state.circuit) return
				e.preventDefault()
				// The context menu key may still send this event after opening the menu itself
				if (performance.now() - keyboardMenu.current < 500) return
				const { clientX: x, clientY: y } = e
				// Right-clicking a part selects it first, so the menu acts on it; on empty canvas it clears the selection
				const canvas = (e.target as Element).closest('canvas.editor-canvas')
				if (!canvas) return setMenu({ x, y, canvas: null, target: 'component' })
				const r = canvas.getBoundingClientRect()
				const at = { x: x - r.left, y: y - r.top }
				void engine.api.selectForContextMenu(at.x, at.y).then((target) => setMenu({ x, y, canvas: at, target: target as MenuTarget }))
			}}
			onDragEnter={(e) => {
				if ([...e.dataTransfer.types].some((t) => t.startsWith(DRAG_TYPE_PREFIX))) setDragOver(true)
			}}
			onDragLeave={(e) => {
				if (!e.currentTarget.contains(e.relatedTarget as Node)) setDragOver(false)
			}}
			onDrop={() => setDragOver(false)}
		>
			<canvas
				ref={circuitCanvas}
				className={`editor-canvas${symbol || documentShown ? ' hidden' : ''}`}
				aria-label={t('circuitEditor')}
				onDoubleClick={() => void textEditor.open()}
				onKeyDown={(e) => {
					openMenuFromKeyboard(e)
					partKeys.onKeyDown(e)
				}}
				onKeyUp={partKeys.onKeyUp}
				onBlur={partKeys.onBlur}
				onFocus={partKeys.onFocus}
			/>
			<div className="sr-only" aria-live="polite">
				{partKeys.announcement}
			</div>
			<canvas
				ref={symbolCanvas}
				className={`editor-canvas${symbol && !documentShown ? '' : ' hidden'}`}
				aria-label={t('symbolEditor')}
				onDoubleClick={() => void textEditor.open()}
				onKeyDown={openMenuFromKeyboard}
			/>
			{textEditor.editor}
			{state.document && (
				<div className="document-host">
					{DocumentEditor ? (
						<ErrorBoundary key={state.document.uuid} label={t('thisEditor')}>
							<DocumentEditor state={state} />
						</ErrorBoundary>
					) : (
						<div className="canvas-empty">
							<div className="canvas-empty-card">
								<strong>{state.document.name}</strong>
								<span>{t('cantEditInBrowser')}</span>
							</div>
						</div>
					)}
				</div>
			)}

			{state.circuit && !documentShown && (
				<div className="canvas-top">
					<div className="canvas-top-grid">
						<div className="canvas-top-start">
							{inSubCircuit ? (
								<nav className="breadcrumbs" aria-label={t('subCircuitNavigation')}>
									<button
										type="button"
										className="icon-btn small"
										onClick={() => engine.navigateTo(state.breadcrumbs.length - 2)}
										title={t('backToEnclosing')}
									>
										<ChevronLeft size={15} />
									</button>
									{state.breadcrumbs.map((name, i) => (
										<span key={i} className="crumb">
											{i > 0 && <ChevronRight size={12} className="crumb-chevron" />}
											{i < state.breadcrumbs.length - 1 ? (
												<button type="button" onClick={() => engine.navigateTo(i)}>
													{name}
												</button>
											) : (
												<span className="current">{name}</span>
											)}
										</span>
									))}
									{!simulating && <span className="pill">{t('readOnly')}</span>}
									{!simulating && state.subCircuit && (
										<button
											type="button"
											className="btn btn-ghost small"
											onClick={() => void engine.openItem(state.subCircuit!)}
											title={t('openToChange')}
										>
											{t('editCircuitNamed', state.breadcrumbs[state.breadcrumbs.length - 1])}
										</button>
									)}
								</nav>
							) : (
								!simulating && (
									<div className="segmented small" role="tablist" aria-label={t('view')}>
										<button
											type="button"
											role="tab"
											aria-selected={!symbol}
											className={!symbol ? 'selected' : ''}
											onClick={() => engine.showSymbol(false)}
											title={t('editCircuitTitle')}
										>
											{t('circuit')}
										</button>
										<button
											type="button"
											role="tab"
											aria-selected={symbol}
											className={symbol ? 'selected' : ''}
											onClick={() => engine.showSymbol(true)}
											title={t('editSymbolTitle', formatShortcut('Mod+Alt+S'))}
										>
											{t('symbol')}
										</button>
									</div>
								)
							)}
						</div>
						<div className="canvas-top-center">
							{simulating && (
								<div className="sim-bar" role="toolbar" aria-label={t('simulation')}>
									<span
										className={`sim-run-state${state.paused ? ' paused' : ''}${state.pauseReason?.kind === 'error' ? ' failed' : ''}`}
										title={run.title ?? run.label}
										role="status"
									>
										<span className="pulse" />
										<span className="sim-run-label">{run.label}</span>
										{run.count !== undefined && (
											<span className="sim-run-count" aria-hidden="true">
												{formatNumber(run.count)}
											</span>
										)}
									</span>
									{(state.inBreakpoint || (state.paused && state.pauseReason?.kind === 'breakpoint')) && (
										<button
											type="button"
											className="btn btn-ghost small"
											onClick={() => void continueWithoutBreakpoints()}
										>
											{t('continueWithoutBreakpoints')}
										</button>
									)}
									<span className="sim-bar-divider" />
									<button
										type="button"
										className="icon-btn"
										onClick={() => engine.togglePause()}
										title={t(state.paused ? 'resume' : 'pause', formatShortcut(command('pause').shortcut ?? ''))}
									>
										{state.paused ? <Play size={16} /> : <Pause size={16} />}
									</button>
									<button
										type="button"
										className="icon-btn"
										onClick={() => engine.step()}
										title={t('step', formatShortcut('Mod+.'))}
										aria-label={t('stepCycle')}
									>
										<SkipForward size={16} />
									</button>
									<MenuButton
										entries={stepMenu}
										className="icon-btn sim-step-more"
										title={t('stepMore')}
										ariaLabel={t('stepMore')}
										returnFocusToCanvas
									>
										<ChevronDown size={13} />
									</MenuButton>
									<button
										type="button"
										className="icon-btn"
										onClick={() => void command('restart').run()}
										title={t('restart', formatShortcut(command('restart').shortcut ?? ''))}
									>
										<RotateCcw size={15} />
									</button>
									<button
										type="button"
										className="icon-btn"
										onClick={() => engine.setSimulating(false)}
										title={t('stop', formatShortcut('Mod+Enter'))}
									>
										<Square size={14} />
									</button>
									<span className="sim-bar-divider" />
									<label className="speed" title={speedTooltip()}>
										<input
											type="range"
											min={MIN_SPEED}
											max={100}
											value={state.speed}
											onChange={(e) => engine.setSpeed(Number(e.target.value))}
											aria-label={t('simulationSpeed')}
										/>
										<span>{speedMeta(state.speed).label}</span>
									</label>
								</div>
							)}
						</div>
						<div className="canvas-top-end">
							{canvasTopItems.map(({ id, component: Item }) => (
								<ErrorBoundary key={id} label={t('thisControl')}>
									<Item state={state} />
								</ErrorBoundary>
							))}
						</div>
					</div>
				</div>
			)}

			{state.circuit && state.componentCount === 0 && !simulating && !symbol && (
				<div className="canvas-empty">
					<div className="canvas-empty-card">
						<strong>{t('startBuilding')}</strong>
						<span>
							{isTouch
								? t('tapToAdd')
								: t('dragToAdd')}
						</span>
						<span className="subtle">
							{wiring.connect} {isTouch ? t('tapSimulate') : t('pressToSimulate', formatShortcut('Mod+Enter'))}
						</span>
					</div>
				</div>
			)}

			{state.circuit &&
				!documentShown &&
				canvasOverlays.map(({ id, component: Overlay }) => (
					<ErrorBoundary key={id} label={t('thisOverlay')}>
						<Overlay state={state} />
					</ErrorBoundary>
				))}
			{/* After the overlays (the drawing tools), which come first with Tab */}
			{state.circuit && (
				<div className="canvas-overlay bottom-right zoom-controls">
					<button type="button" className="icon-btn" onClick={() => engine.zoomOut()} title={t('zoomOut', formatShortcut('Mod+-'))}>
						<Minus size={15} />
					</button>
					<button
						type="button"
						className="zoom-value"
						onClick={() => engine.zoomToNormal()}
						title={t('zoomReset', formatPercent(1), formatShortcut(command('zoomNormal').shortcut ?? ''))}
					>
						<ZoomLevel />
					</button>
					<button type="button" className="icon-btn" onClick={() => engine.zoomIn()} title={t('zoomIn', formatShortcut('Mod+='))}>
						<Plus size={15} />
					</button>
					<span className="zoom-divider" />
					<button type="button" className="icon-btn" onClick={() => engine.zoomToFit()} title={t('zoomFit', formatShortcut('Mod+0'))}>
						<Maximize size={14} />
					</button>
				</div>
			)}

			{!documentShown && <SideViews state={state} />}
			{menu && (
				<Menu
					entries={contextMenu(menu)}
					x={menu.x}
					y={menu.y}
					plain
					onClose={(reason) => {
						setMenu(null)
						if (reason === 'escape' || reason === 'tab') focusActiveCanvas()
					}}
				/>
			)}
		</main>
	)
}

/** The zoom level in percent; re-renders on its own while zooming. */
function ZoomLevel() {
	const zoom = useEngine(() => engine.zoom)
	return <>{formatPercent(zoom / (window.devicePixelRatio || 1))}</>
}
