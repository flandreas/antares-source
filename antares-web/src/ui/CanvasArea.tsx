import { useState } from 'react'
import { ChevronLeft, ChevronRight, Maximize, Minus, Pause, Play, Plus, SkipForward, Square } from 'lucide-react'
import { DRAG_TYPE_PREFIX, engine } from '../core/engine'
import type { EditorState } from '../core/types'
import { command } from './commands'
import { formatShortcut, useEngineCanvas } from './hooks'
import { Menu, type MenuEntry } from './Menu'
import { SideViews } from './SideViews'
import { useConnectMethod, wiringHints } from './Preferences'
import { canvasContextActions, canvasOverlays, canvasTopItems, documentEditors } from './features/registry'
import { documentationMenuEntries } from './features/docs'
import { ErrorBoundary } from './ErrorBoundary'

export function CanvasArea({ state }: { state: EditorState }) {
	const [menu, setMenu] = useState<{ x: number; y: number } | null>(null)
	const [dragOver, setDragOver] = useState(false)
	// Palette items can be dropped while editing; the editor checks the rest (e.g. read-only sub-circuits)
	const acceptDrop = (types: string[]) => engine.state.mode === 'edit' && types.some((t) => t.startsWith(DRAG_TYPE_PREFIX))
	const circuitCanvas = useEngineCanvas('bindCanvas', [], { acceptDrop })
	const symbolCanvas = useEngineCanvas('bindSymbolCanvas')

	const DocumentEditor = state.document ? documentEditors[state.document.kind] : undefined
	const documentShown = state.document !== null
	const symbol = state.view === 'symbol'
	const simulating = state.mode === 'simulate'
	const inSubCircuit = state.breadcrumbs.length > 1
	const wiring = wiringHints(useConnectMethod())

	const contextMenu = (): MenuEntry[] => {
		const entry = (id: string): MenuEntry => {
			const c = command(id)
			return { label: c.label, shortcut: c.shortcut, disabled: !c.enabled(state), onSelect: c.run }
		}
		if (simulating) return [entry('simulate'), entry('pause'), entry('step'), 'separator', entry('zoomFit')]
		return [
			entry('cut'),
			entry('copy'),
			entry('paste'),
			entry('duplicate'),
			entry('delete'),
			'separator',
			entry('rotateRight'),
			entry('rotateLeft'),
			entry('toFront'),
			entry('toBack'),
			'separator',
			entry('selectAll'),
			...documentationMenuEntries(),
			...(state.canOpenInSideView
				? ([{ label: 'Open in separate view', onSelect: () => void engine.api.openInSideView() }] as MenuEntry[])
				: []),
			...canvasContextActions.flatMap((a): MenuEntry[] => {
				const entries = a.entries(state)
				return entries.length > 0 ? ['separator', ...entries] : []
			}),
			'separator',
			entry('zoomFit'),
		]
	}

	return (
		<main
			className={`canvas-area${simulating ? ' simulating' : ''}${dragOver ? ' drag-over' : ''}${state.sideViews.length > 0 && !documentShown ? ' has-side' : ''}`}
			onContextMenu={(e) => {
				if (!state.circuit) return
				e.preventDefault()
				setMenu({ x: e.clientX, y: e.clientY })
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
			/>
			<canvas
				ref={symbolCanvas}
				className={`editor-canvas${symbol && !documentShown ? '' : ' hidden'}`}
				aria-label="Symbol editor"
			/>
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
									<span className={`sim-run-state${state.paused ? ' paused' : ''}`}>
										<span className="pulse" />
										{state.paused ? 'Paused' : 'Running'}
									</span>
									<span className="sim-bar-divider" />
									<button
										type="button"
										className="icon-btn"
										onClick={() => engine.togglePause()}
										title={`${state.paused ? 'Resume' : 'Pause'} (${formatShortcut('Mod+P')})`}
									>
										{state.paused ? <Play size={16} /> : <Pause size={16} />}
									</button>
									<button
										type="button"
										className="icon-btn"
										onClick={() => engine.step()}
										title={`Single step (${formatShortcut('Mod+.')})`}
									>
										<SkipForward size={16} />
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
									<label className="speed" title="Simulation speed">
										<input
											type="range"
											min={0}
											max={100}
											value={state.speed}
											onChange={(e) => engine.setSpeed(Number(e.target.value))}
											aria-label="Simulation speed"
										/>
										<span>{state.speed <= 33 ? 'Explore' : state.speed <= 66 ? 'Observe' : 'Use'}</span>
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
						<span>Drag components from the palette onto the canvas, or click one to add it here.</span>
						<span className="subtle">
							{wiring.connect} Press {formatShortcut('Mod+Enter')} to simulate.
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
						title={`Reset to 100% (${formatShortcut('Mod+1')})`}
					>
						{Math.round((state.zoom * 100) / (window.devicePixelRatio || 1))}%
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
			{menu && <Menu entries={contextMenu()} x={menu.x} y={menu.y} onClose={() => setMenu(null)} />}
		</main>
	)
}
