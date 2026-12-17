// A drag preview for items that can be dropped onto the circuit: over the canvas the editor draws the component
// itself where it would be placed, so the browser's drag image would show it twice. The browser image is therefore
// transparent, and this small chip follows the pointer everywhere else.
import { type DragEvent, type ReactNode, useEffect, useState } from 'react'
import { createPortal } from 'react-dom'

// setDragImage needs a loaded image
const TRANSPARENT = new Image()
TRANSPARENT.src = 'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7'

interface Preview {
	content: ReactNode
	x: number
	y: number
	overCanvas: boolean
}

let current: Preview | null = null
const listeners = new Set<() => void>()
const changed = () => listeners.forEach((l) => l())

/** Starts showing [content] next to the pointer for the drag started by [e], instead of the browser's drag image. */
export function startDragPreview(e: DragEvent, content: ReactNode) {
	e.dataTransfer.setDragImage(TRANSPARENT, 0, 0)
	current = { content, x: e.clientX, y: e.clientY, overCanvas: false }
	changed()
	const onOver = (ev: globalThis.DragEvent) => {
		if (!current) return
		current = { ...current, x: ev.clientX, y: ev.clientY, overCanvas: !!(ev.target as Element | null)?.closest?.('.canvas-area') }
		changed()
	}
	const onEnd = () => {
		current = null
		changed()
		document.removeEventListener('dragover', onOver, true)
		document.removeEventListener('dragend', onEnd, true)
		document.removeEventListener('drop', onEnd, true)
	}
	document.addEventListener('dragover', onOver, true)
	document.addEventListener('dragend', onEnd, true)
	document.addEventListener('drop', onEnd, true)
}

/** Renders the preview of the running drag, if any. Mount once. */
export function DragPreview() {
	const [, setVersion] = useState(0)
	useEffect(() => {
		const listener = () => setVersion((v) => v + 1)
		listeners.add(listener)
		return () => {
			listeners.delete(listener)
		}
	}, [])
	if (!current || current.overCanvas) return null
	return createPortal(
		<div className="drag-preview" style={{ transform: `translate(${current.x + 12}px, ${current.y + 10}px)` }} aria-hidden>
			{current.content}
		</div>,
		document.body,
	)
}
