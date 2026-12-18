// Edits the text of a text or label component in place on the canvas, instead of only in the inspector.
import { useEffect, useRef, useState } from 'react'
import { engine } from '../core/engine'
import type { EditorState } from '../core/types'
import type { ToolsState } from './features/tools/api'
import { formatShortcut, useQuery } from './hooks'
import { t } from '../i18n/en/common'

interface Target {
	x: number
	y: number
	width: number
	height: number
	value: string
	multiline: boolean
	/** Whether the component was just placed with its tool, so that leaving it empty removes it again */
	placed: boolean
}

/**
 * The text of the single selected text or label (placed with the text and label tools), if the circuit can be
 * edited. Circuit parts (which have a model) may have a label too, but it is edited in the inspector: a double-click
 * on them does what it does for them, e.g. opens the memory contents of a RAM.
 */
function textProperty() {
	if (engine.state.mode !== 'edit' || engine.state.selectionCount !== 1) return null
	const properties = engine.properties?.properties ?? []
	if (properties.some((p) => p.key === 'modelId')) return null
	const p = properties.find((p) => p.key === 'text')
	return p && (p.type === 'text' || p.type === 'multiline') ? p : null
}

/**
 * Returns the editor overlay and a function that opens it for the selected component. It also opens right after a
 * text or label was placed with its tool.
 */
export function useInlineTextEditor(state: EditorState) {
	const [target, setTarget] = useState<Target | null>(null)

	const open = async (placed = false) => {
		// The selection may change with the event that asks for editing (e.g. a double-click)
		await engine.call(['$host', 'noop'])
		const p = textProperty()
		if (!p) return
		const bounds = JSON.parse(await engine.api.selectionBounds()) as Omit<Target, 'value' | 'multiline'> | null
		if (bounds) setTarget({ ...bounds, value: String(p.value ?? ''), multiline: p.type === 'multiline', placed })
	}

	// A text tool returns to selection once it placed its component, which is then selected
	const tool = useQuery<ToolsState>('tools.state')?.tool ?? null
	const lastTool = useRef<string | null>(null)
	useEffect(() => {
		const placed = (lastTool.current === 'text' || lastTool.current === 'label') && tool === 'select'
		lastTool.current = tool
		if (placed && state.selectionCount === 1) void open(true)
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [tool, state.selectionCount])

	const editor = target && (
		<InlineEditor
			key={`${target.x},${target.y}`}
			target={target}
			onDone={(value) => {
				// Like in Figma, a text just placed and left empty is removed again
				if (target.placed && (value ?? target.value).trim() === '') engine.perform('delete')
				else if (value !== null && value !== target.value) engine.setProperty('text', value)
				setTarget(null)
				document.querySelector<HTMLCanvasElement>('canvas.editor-canvas:not(.hidden)')?.focus({ preventScroll: true })
			}}
		/>
	)
	return { open, editor }
}

function InlineEditor({ target, onDone }: { target: Target; onDone: (value: string | null) => void }) {
	const [value, setValue] = useState(target.value)
	const ref = useRef<HTMLTextAreaElement | null>(null)
	const done = useRef(false)
	const finish = (v: string | null) => {
		if (done.current) return
		done.current = true
		onDone(v)
	}
	useEffect(() => {
		const textarea = ref.current
		textarea?.focus()
		textarea?.select()
		// The editor stays where it opened, so panning or zooming the canvas (also by pinching over it) finishes the edit
		const onWheel = (e: WheelEvent) => {
			if ((e.target as Element | null)?.closest('.canvas-area') && (e.target !== textarea || e.ctrlKey || e.metaKey)) textarea?.blur()
		}
		window.addEventListener('wheel', onWheel, { capture: true, passive: true })
		return () => window.removeEventListener('wheel', onWheel, { capture: true })
	}, [])
	return (
		<div className="inline-text-editor" style={{ left: target.x, top: target.y }}>
			<textarea
				ref={ref}
				aria-label={t('text')}
				style={{ minWidth: Math.max(target.width, 120), minHeight: Math.max(target.height, 28) }}
				value={value}
				rows={target.multiline ? Math.max(2, value.split('\n').length) : 1}
				onChange={(e) => setValue(e.target.value)}
				onBlur={() => finish(value)}
				onKeyDown={(e) => {
					e.stopPropagation()
					// Escape finishes editing like in Figma, keeping the text
					if (e.key === 'Escape') finish(value)
					// Enter confirms single-line texts; multi-line texts take ⌘/Ctrl+Enter
					else if (e.key === 'Enter' && (!target.multiline || e.metaKey || e.ctrlKey)) {
						e.preventDefault()
						finish(value)
					}
				}}
			/>
			{target.multiline && <span className="inline-text-editor-hint">{t('toFinish', formatShortcut('Mod+Enter'))}</span>}
		</div>
	)
}
