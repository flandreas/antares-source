import { type KeyboardEvent, type MutableRefObject, useCallback, useEffect, useRef, useState } from 'react'
import { ChevronLeft, ChevronRight, Maximize, Minus, Pause, Play, Plus, RotateCcw, SkipForward, Square } from 'lucide-react'
import { DRAG_TYPE_PREFIX, engine } from '../core/engine'
import { remeasureCanvases } from '../core/canvasHost'
import type { EditorState } from '../core/types'
import { bottomPanel } from './features/analysis/store'
import { command } from './commands'
import { formatShortcut, isTouch, useEngine, useEngineCanvas } from './hooks'
import { focusActiveCanvas, Menu, type MenuEntry } from './Menu'
import { SideViews } from './SideViews'
import { useConnectMethod, wiringHints } from './Preferences'
import { canvasContextActions, canvasOverlays, canvasTopItems, documentEditors } from './features/registry'
import { documentationMenuEntries } from './features/docs'
import { ErrorBoundary } from './ErrorBoundary'
import { useInlineTextEditor } from './InlineTextEditor'
import { simulationApi } from './features/simulation/api'
import { MIN_SPEED, SPEED_TOOLTIP, speedMeta } from './features/simulation'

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

/** Turns off the soft and scenario breakpoints that are on, then resumes. */
/** The state shown in the simulation bar, and an explanation for its tooltip. */
function runState(state: EditorState): { label: string; title?: string } {
	const reason = state.pauseReason
	if (state.stepping) return { label: 'Stepping…', title: 'Running to the next clock edge or breakpoint' }
	if (!state.paused) return { label: 'Running' }
	if (state.inBreakpoint || reason?.kind === 'breakpoint')
		return { label: 'At breakpoint', title: 'A breakpoint paused the simulation. Resume runs on; Step stops at the next one.' }
	if (reason?.kind === 'issue') return { label: `Paused: ${reason.text}`, title: 'Paused on an issue, see Issues' }
	if (reason?.kind === 'error') return { label: 'Paused: internal error', title: 'The simulation failed and paused' }
	if (reason?.text === 'Settled') return { label: 'Paused: settled', title: 'Nothing changes until an input does' }
	if (reason) return { label: 'Paused', title: `${reason.text} within 2 seconds; the step paused there` }
	return { label: 'Paused' }
}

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
type MenuTarget = 'component' | 'canvas' | 'subCircuit' | 'simulation'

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

	// A pause on an issue shows the issue, like a failed start shows the design errors
	const issuePause = state.paused && state.pauseReason?.kind === 'issue' ? state.pauseReason.text : null
	useEffect(() => {
		if (issuePause) bottomPanel.show('issues')
	}, [issuePause])

	const contextMenu = ({ target, canvas }: ContextMenuAt): MenuEntry[] => {
		const entry = (id: string): MenuEntry => {
			const c = command(id)
			return { label: c.label, shortcut: c.shortcut, disabled: !c.enabled(state), onSelect: c.run }
		}
		if (target === 'subCircuit' && canvas) {
			return [
				{ label: 'Open circuit', onSelect: () => void engine.api.openSubCircuitAt(canvas.x, canvas.y, false) },
				{ label: 'Open in separate view', onSelect: () => void engine.api.openSubCircuitAt(canvas.x, canvas.y, true) },
				'separator',
				entry('simulate'),
				entry('pause'),
				entry('step'),
				'separator',
				entry('zoomFit'),
			]
		}
		if (simulating) return [entry('simulate'), entry('pause'), entry('step'), 'separator', entry('zoomFit')]
		if (target === 'canvas') {
			const paste = command('paste')
			return [
				{
					label: canvas ? 'Paste here' : paste.label,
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
		return [
			entry('cut'),
			entry('copy'),
			entry('paste'),
			entry('duplicate'),
			entry('delete'),
			'separator',
			entry('rotateRight'),
			entry('rotateLeft'),
			'separator',
			...documentationMenuEntries(),
			...(state.canOpenInSideView
				? ([{ label: 'Open in separate view', onSelect: () => void engine.api.openInSideView() }] as MenuEntry[])
				: []),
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
				aria-label="Circuit editor"
				onDoubleClick={() => void textEditor.open()}
				onKeyDown={openMenuFromKeyboard}
			/>
			<canvas
				ref={symbolCanvas}
				className={`editor-canvas${symbol && !documentShown ? '' : ' hidden'}`}
				aria-label="Symbol editor"
				onDoubleClick={() => void textEditor.open()}
				onKeyDown={openMenuFromKeyboard}
			/>
			{textEditor.editor}
			{state.document && (
				<div className="document-host">
					{DocumentEditor ? (
						<ErrorBoundary key={state.document.uuid} label="This editor">
							<DocumentEditor state={state} />
						</ErrorBoundary>
					) : (
						<div className="canvas-empty">
							<div className="canvas-empty-card">
								<strong>{state.document.name}</strong>
								<span>This kind of item can’t be edited in the browser yet.</span>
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
								<nav className="breadcrumbs" aria-label="Sub-circuit navigation">
									<button
										type="button"
										className="icon-btn small"
										onClick={() => engine.navigateTo(state.breadcrumbs.length - 2)}
										title="Back to the enclosing circuit (Esc)"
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
									{!simulating && <span className="pill">Read-only</span>}
									{!simulating && state.subCircuit && (
										<button
											type="button"
											className="btn btn-ghost small"
											onClick={() => void engine.openItem(state.subCircuit!)}
											title="Open this circuit to change it"
										>
											Edit {state.breadcrumbs[state.breadcrumbs.length - 1]}
										</button>
									)}
								</nav>
							) : (
								!simulating && (
									<div className="segmented small" role="tablist" aria-label="View">
										<button
											type="button"
											role="tab"
											aria-selected={!symbol}
											className={!symbol ? 'selected' : ''}
											onClick={() => engine.showSymbol(false)}
											title="Edit the circuit"
										>
											Circuit
										</button>
										<button
											type="button"
											role="tab"
											aria-selected={symbol}
											className={symbol ? 'selected' : ''}
											onClick={() => engine.showSymbol(true)}
											title={`Edit the symbol shown when this circuit is used inside other circuits (${formatShortcut('Mod+Alt+S')})`}
										>
											Symbol
										</button>
									</div>
								)
							)}
						</div>
						<div className="canvas-top-center">
							{simulating && (
								<div className="sim-bar" role="toolbar" aria-label="Simulation">
									<span
										className={`sim-run-state${state.paused ? ' paused' : ''}${state.pauseReason?.kind === 'error' ? ' failed' : ''}`}
										title={run.title}
										role="status"
									>
										<span className="pulse" />
										<span className="sim-run-label">{run.label}</span>
									</span>
									{(state.inBreakpoint || (state.paused && state.pauseReason?.kind === 'breakpoint')) && (
										<button
											type="button"
											className="btn btn-ghost small"
											onClick={() => void continueWithoutBreakpoints()}
										>
											Continue without breakpoints
										</button>
									)}
									<span className="sim-bar-divider" />
									<button
										type="button"
										className="icon-btn"
										onClick={() => engine.togglePause()}
										title={`${state.paused ? 'Resume' : 'Pause'} (${formatShortcut(command('pause').shortcut ?? '')})`}
									>
										{state.paused ? <Play size={16} /> : <Pause size={16} />}
									</button>
									<button
										type="button"
										className="icon-btn"
										onClick={() => engine.step()}
										title={`Step to the next clock edge or breakpoint (${formatShortcut('Mod+.')})`}
									>
										<SkipForward size={16} />
									</button>
									<button
										type="button"
										className="icon-btn"
										onClick={() => void command('restart').run()}
										title={`Restart from the beginning (${formatShortcut(command('restart').shortcut ?? '')})`}
									>
										<RotateCcw size={15} />
									</button>
									<button
										type="button"
										className="icon-btn"
										onClick={() => engine.setSimulating(false)}
										title={`Stop simulation (${formatShortcut('Mod+Enter')})`}
									>
										<Square size={14} />
									</button>
									<span className="sim-bar-divider" />
									<label className="speed" title={SPEED_TOOLTIP}>
										<input
											type="range"
											min={MIN_SPEED}
											max={100}
											value={state.speed}
											onChange={(e) => engine.setSpeed(Number(e.target.value))}
											aria-label="Simulation speed"
										/>
										<span>{speedMeta(state.speed).label}</span>
									</label>
								</div>
							)}
						</div>
						<div className="canvas-top-end">
							{canvasTopItems.map(({ id, component: Item }) => (
								<ErrorBoundary key={id} label="This control">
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
						<strong>Start building</strong>
						<span>
							{isTouch
								? 'Tap a component in the sidebar to add it here.'
								: 'Drag components from the palette onto the canvas, or click one to add it here.'}
						</span>
						<span className="subtle">
							{wiring.connect} {isTouch ? 'Then tap Simulate to try it.' : `Press ${formatShortcut('Mod+Enter')} to simulate.`}
						</span>
					</div>
				</div>
			)}

			{state.circuit && (
				<div className="canvas-overlay bottom-right zoom-controls">
					<button type="button" className="icon-btn" onClick={() => engine.zoomOut()} title={`Zoom out (${formatShortcut('Mod+-')})`}>
						<Minus size={15} />
					</button>
					<button
						type="button"
						className="zoom-value"
						onClick={() => engine.zoomToNormal()}
						title={`Reset to 100% (${formatShortcut(command('zoomNormal').shortcut ?? '')})`}
					>
						<ZoomLevel />
					</button>
					<button type="button" className="icon-btn" onClick={() => engine.zoomIn()} title={`Zoom in (${formatShortcut('Mod+=')})`}>
						<Plus size={15} />
					</button>
					<span className="zoom-divider" />
					<button type="button" className="icon-btn" onClick={() => engine.zoomToFit()} title={`Zoom to fit (${formatShortcut('Mod+0')})`}>
						<Maximize size={14} />
					</button>
				</div>
			)}

			{state.circuit &&
				!documentShown &&
				canvasOverlays.map(({ id, component: Overlay }) => (
					<ErrorBoundary key={id} label="This overlay">
						<Overlay state={state} />
					</ErrorBoundary>
				))}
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
	return <>{Math.round((zoom * 100) / (window.devicePixelRatio || 1))}%</>
}
