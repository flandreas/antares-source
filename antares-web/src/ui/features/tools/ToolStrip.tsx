// The drawing tools strip (desktop: the drawing toolbar of GraphPanelViewSwing and ContainerToolBarBuilder) with
// the grid and snap toggles of the desktop's settings toolbar, plus the tools' keyboard shortcuts.
import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { Circle, Grid3x3, Magnet, Microchip, MousePointer2, Shapes, Square, Type } from 'lucide-react'
import { engine } from '../../../core/engine'
import { matches } from '../../commands'
import { formatShortcut, isTypingTarget, useMediaQuery } from '../../hooks'
import { lazyComponent } from '../registry'
import { toolsApi, type ToolId, type ToolsState } from './api'
import { t } from '../../../i18n/en/tools'

/** A line icon in the style of lucide's icons. */
function LineIcon({ d }: { d: string }) {
	return (
		<svg width={16} height={16} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={2} strokeLinecap="round" strokeLinejoin="round" aria-hidden>
			<path d={d} />
		</svg>
	)
}

interface ToolInfo {
	/** Message key of the name */
	label: 'toolSelect' | 'toolText' | 'toolLabel' | 'toolRectangle' | 'toolEllipse' | 'toolPolyline' | 'toolQuadCurve' | 'toolCubicCurve' | 'toolDilCase'
	shortcut: string
	icon: ReactNode
}

export const toolInfo: Record<ToolId, ToolInfo> = {
	select: { label: 'toolSelect', shortcut: 'V', icon: <MousePointer2 size={16} /> },
	text: { label: 'toolText', shortcut: 'T', icon: <Type size={16} /> },
	label: { label: 'toolLabel', shortcut: 'T', icon: <Type size={16} /> },
	rectangle: { label: 'toolRectangle', shortcut: 'B', icon: <Square size={16} /> },
	ellipse: { label: 'toolEllipse', shortcut: 'O', icon: <Circle size={16} /> },
	polyline: { label: 'toolPolyline', shortcut: 'L', icon: <LineIcon d="M3 18 9 7l6 9 6-11" /> },
	quadCurve: { label: 'toolQuadCurve', shortcut: 'C', icon: <LineIcon d="M3 19Q12-3 21 19" /> },
	cubicCurve: { label: 'toolCubicCurve', shortcut: 'Shift+C', icon: <LineIcon d="M3 18C8 0 16 24 21 6" /> },
	dilCase: { label: 'toolDilCase', shortcut: 'D', icon: <Microchip size={16} /> },
}

/** Message keys of the hints shown while a tool is active, since the tools are used differently (click, drag, or click points). */
const toolHints: Partial<Record<ToolId, 'hintText' | 'hintLabel' | 'hintRectangle' | 'hintEllipse' | 'hintPolyline' | 'hintQuadCurve' | 'hintCubicCurve' | 'hintDilCase'>> = {
	text: 'hintText',
	label: 'hintLabel',
	rectangle: 'hintRectangle',
	ellipse: 'hintEllipse',
	polyline: 'hintPolyline',
	quadCurve: 'hintQuadCurve',
	cubicCurve: 'hintCubicCurve',
	dilCase: 'hintDilCase',
}

/**
 * Handles the tool shortcuts (letters without modifiers, Escape for selection) and select next/previous for the
 * editor the tools apply to. [inDialog] enables them while the sub-circuit symbol dialog is open.
 */
export function useToolShortcuts(enabled: boolean, inDialog = false) {
	useEffect(() => {
		if (!enabled) return
		const onKey = (e: KeyboardEvent) => {
			if (e.defaultPrevented || isTypingTarget(e.target)) return
			if (!inDialog && document.querySelector('.dialog-backdrop, .projects-home')) return
			if (engine.state.mode !== 'edit') return
			const s = toolsApi.current()
			if (!s) return
			if (matches(e, 'Alt+Shift+ArrowRight') || matches(e, 'Alt+Shift+ArrowLeft')) {
				e.preventDefault()
				void toolsApi.perform(e.key === 'ArrowRight' ? 'selectNext' : 'selectPrevious')
				return
			}
			if (!s.toolsEnabled) return
			if (e.key === 'Escape' && s.tool !== 'select') {
				e.preventDefault()
				e.stopImmediatePropagation()
				void toolsApi.setTool('select')
				return
			}
			const tool = s.tools.find((t) => matches(e, toolInfo[t].shortcut))
			if (tool) {
				e.preventDefault()
				void toolsApi.setTool(tool)
			}
		}
		// Capture phase, so that Escape returns to selection before dialogs close on it
		window.addEventListener('keydown', onKey, true)
		return () => window.removeEventListener('keydown', onKey, true)
	}, [enabled, inDialog])
}

const FigurePalette = lazyComponent(() => import('./FigurePalette').then((m) => m.FigurePalette))

/** The vertical strip of drawing tools and snap toggles for the editor described by [tools]. */
export function ToolStrip({ tools, className = '' }: { tools: ToolsState; className?: string }) {
	const disabled = !tools.toolsEnabled
	const hintKey = toolHints[tools.tool]
	const hint = hintKey && t(hintKey)
	const [figures, setFigures] = useState(false)
	const closeFigures = useCallback(() => setFigures(false), [])
	const showFigures = figures && !disabled && tools.target !== 'circuit'
	// On phones the strip is one button showing the current tool, which opens the strip until a tool is chosen
	const compact = useMediaQuery('(max-width: 560px)') && !className.includes('in-dialog')
	const [expanded, setExpanded] = useState(false)
	const strip = useRef<HTMLDivElement>(null)
	useEffect(() => {
		if (!expanded) return
		const onDown = (e: PointerEvent) => !strip.current?.contains(e.target as Node) && setExpanded(false)
		window.addEventListener('pointerdown', onDown, true)
		return () => window.removeEventListener('pointerdown', onDown, true)
	}, [expanded])
	if (compact && !expanded) {
		const current = toolInfo[tools.tool]
		return (
			<div className={`tool-strip ${className}`} role="toolbar" aria-label={t('drawingTools')}>
				<button
					type="button"
					className={`icon-btn${tools.tool !== 'select' ? ' active' : ''}`}
					aria-expanded={false}
					disabled={disabled}
					title={t('drawingToolsCurrent', t(current.label))}
					aria-label={t('drawingToolsCurrent', t(current.label))}
					onClick={() => setExpanded(true)}
				>
					{current.icon}
				</button>
			</div>
		)
	}
	return (
		<div ref={strip} className={`tool-strip ${className}`} role="toolbar" aria-label={t('drawingTools')} aria-orientation="vertical">
			{tools.tools.map((id) => {
				const info = toolInfo[id]
				const active = tools.tool === id
				return (
					<button
						key={id}
						type="button"
						className={`icon-btn${active ? ' active' : ''}`}
						aria-pressed={active}
						disabled={disabled}
						title={t('toolTitle', t(info.label), formatShortcut(info.shortcut))}
						onClick={() => {
							void toolsApi.setTool(id)
							setExpanded(false)
						}}
					>
						{info.icon}
					</button>
				)
			})}
			{tools.target !== 'circuit' && (
				<button
					type="button"
					className={`icon-btn figure-toggle${showFigures ? ' active' : ''}`}
					aria-pressed={showFigures}
					aria-haspopup="dialog"
					disabled={disabled}
					title={t('figuresTitle')}
					onClick={() => setFigures(!figures)}
				>
					<Shapes size={16} />
				</button>
			)}
			<span className="tool-strip-divider" />
			<button
				type="button"
				className={`icon-btn${tools.gridSnap ? ' active' : ''}`}
				aria-pressed={tools.gridSnap}
				disabled={disabled}
				title={t('snapToGrid')}
				onClick={() => void toolsApi.toggleGridSnap()}
			>
				<Grid3x3 size={16} />
			</button>
			<button
				type="button"
				className={`icon-btn${tools.componentSnap ? ' active' : ''}`}
				aria-pressed={tools.componentSnap}
				disabled={disabled}
				title={t('snapToComponentsAlign')}
				onClick={() => void toolsApi.toggleComponentSnap()}
			>
				<Magnet size={16} />
			</button>
			{hint && !disabled && !showFigures && <div className="tool-strip-hint">{hint}</div>}
			{showFigures && <FigurePalette onClose={closeFigures} />}
		</div>
	)
}
