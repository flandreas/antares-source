// Shows a canvas drawn by the engine worker and forwards its input (see Kotlin CanvasSurface).
import type { CanvasBinding, CanvasMetrics, InputEvent } from './protocol'

export interface CanvasPort {
	attach(canvas: OffscreenCanvas, binding: CanvasBinding, metrics: CanvasMetrics): number
	resize(id: number, metrics: CanvasMetrics): void
	input(id: number, event: InputEvent): void
	focus(id: number, focused: boolean): void
	detach(id: number): void
	onCursor(id: number, listener: ((cursor: string) => void) | null): void
	onFocusRequest(id: number, listener: (() => void) | null): void
}

export interface AttachOptions {
	/** Whether a drag with HTML drag data [types] may be dropped, e.g. palette items onto an editable circuit. */
	acceptDrop?: (types: string[]) => boolean
	/** CSS pixels at the top and left of the canvas covered by page controls; call [remeasureCanvases] when they change. */
	insets?: () => { top: number; left: number }
}

const remeasures = new Set<() => void>()

/** Sends fresh metrics of all attached canvases, e.g. after page controls over them changed size. */
export function remeasureCanvases() {
	remeasures.forEach((r) => r())
}

/** Keys whose browser default (scrolling, navigating back) must not happen while the canvas has the focus. */
const CANVAS_KEYS = new Set(['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', ' ', 'Backspace'])

const DRAG_THRESHOLD = 8
const DOUBLE_TAP_TIME = 350
const DOUBLE_TAP_DISTANCE = 24
const LONG_PRESS_TIME = 550

function isTypingTarget(target: Element | null): boolean {
	if (!target) return false
	const tag = target.tagName
	return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || (target as HTMLElement).isContentEditable
}

function modifiers(e: MouseEvent | KeyboardEvent) {
	return { shiftKey: e.shiftKey, ctrlKey: e.ctrlKey, altKey: e.altKey, metaKey: e.metaKey }
}

/**
 * Hands [element] over to the engine worker, which draws on it and receives its input.
 * Returns a function that detaches it. A canvas can only be attached once.
 */
export function attachCanvas(port: CanvasPort, element: HTMLCanvasElement, binding: CanvasBinding, options: AttachOptions = {}): () => void {
	const metrics = () => {
		const rect = element.getBoundingClientRect()
		const insets = options.insets?.() ?? { top: 0, left: 0 }
		return { cssWidth: rect.width, cssHeight: rect.height, dpr: window.devicePixelRatio || 1, topInset: insets.top, leftInset: insets.left }
	}
	const id = port.attach(element.transferControlToOffscreen(), binding, metrics())
	if (element.tabIndex < 0) element.tabIndex = 0
	element.style.touchAction = 'none'

	const disposers: Array<() => void> = []
	const on = <K extends keyof HTMLElementEventMap>(
		type: K,
		listener: (e: HTMLElementEventMap[K]) => void,
		opts?: AddEventListenerOptions,
	) => {
		element.addEventListener(type, listener, opts)
		disposers.push(() => element.removeEventListener(type, listener, opts))
	}
	const offset = (e: { clientX: number; clientY: number }) => {
		const rect = element.getBoundingClientRect()
		return { offsetX: e.clientX - rect.left, offsetY: e.clientY - rect.top }
	}

	// Mouse moves are coalesced per frame; other input flushes a pending move first to keep the order
	let pendingMove: InputEvent | null = null
	let moveFrame = 0
	const flushMove = () => {
		cancelAnimationFrame(moveFrame)
		moveFrame = 0
		if (pendingMove) port.input(id, pendingMove)
		pendingMove = null
	}
	const send = (event: InputEvent) => {
		flushMove()
		port.input(id, event)
	}
	const mouse = (e: MouseEvent): InputEvent => ({
		type: e.type,
		...offset(e),
		button: e.button,
		buttons: e.buttons,
		detail: e.detail,
		...modifiers(e),
	})

	on('mousemove', (e) => {
		pendingMove = mouse(e)
		moveFrame ||= requestAnimationFrame(flushMove)
		// Hovering focuses the canvas like on the desktop, where interactions such as connecting pins need the focus
		if (document.activeElement !== element && !isTypingTarget(document.activeElement)) element.focus({ preventScroll: true })
	})
	for (const type of ['mousedown', 'mouseup', 'click', 'dblclick', 'mouseleave'] as const) {
		on(type, (e) => send(mouse(e)))
	}
	on('mousedown', () => element.focus({ preventScroll: true }))
	// Keep receiving mouse events while dragging outside the canvas, so drags always end cleanly
	on('pointerdown', (e) => {
		if (e.pointerType === 'mouse') element.setPointerCapture(e.pointerId)
	})

	for (const type of ['keydown', 'keyup'] as const) {
		on(type, (e) => {
			if (CANVAS_KEYS.has(e.key) && !e.metaKey && !e.ctrlKey) e.preventDefault()
			send({ type: e.type, key: e.key, code: e.code, repeat: e.repeat, ...modifiers(e) })
		})
	}
	on('focus', () => port.focus(id, true))
	on('blur', () => port.focus(id, false))

	// Browser conventions for the wheel: scroll pans, pinch (ctrlKey) or ⌘/Ctrl + scroll zooms at the pointer
	on(
		'wheel',
		(e) => {
			e.preventDefault()
			const scale = e.deltaMode === 1 ? 16 : e.deltaMode === 2 ? 400 : 1
			const dx = e.deltaX * scale
			const dy = e.deltaY * scale
			if (e.ctrlKey || e.metaKey) send({ type: 'antares-zoom', factor: Math.exp(-dy * 0.01), ...offset(e) })
			else if (e.shiftKey && dx === 0) send({ type: 'antares-pan', dx: -dy, dy: 0 })
			else send({ type: 'antares-pan', dx: -dx, dy: -dy })
		},
		{ passive: false },
	)

	for (const type of ['dragenter', 'dragover', 'drop', 'dragleave'] as const) {
		on(type, (e) => {
			const types = [...(e.dataTransfer?.types ?? [])]
			if (type !== 'dragleave' && options.acceptDrop?.(types)) e.preventDefault()
			send({ type, ...offset(e), dataTransfer: { types } })
		})
	}

	disposers.push(touchInput(element, send, offset))

	port.onCursor(id, (cursor) => {
		element.style.cursor = cursor
	})
	port.onFocusRequest(id, () => element.focus({ preventScroll: true }))

	let resizeFrame = 0
	const resize = () => {
		cancelAnimationFrame(resizeFrame)
		resizeFrame = requestAnimationFrame(() => port.resize(id, metrics()))
	}
	remeasures.add(resize)
	const observer = new ResizeObserver(resize)
	observer.observe(element)
	// Moving the window to a screen with another pixel ratio changes the canvas resolution
	let media: MediaQueryList | null = null
	const watchRatio = () => {
		media?.removeEventListener('change', onRatio)
		media = window.matchMedia(`(resolution: ${window.devicePixelRatio}dppx)`)
		media.addEventListener('change', onRatio)
	}
	const onRatio = () => {
		watchRatio()
		resize()
	}
	watchRatio()

	return () => {
		remeasures.delete(resize)
		observer.disconnect()
		media?.removeEventListener('change', onRatio)
		cancelAnimationFrame(moveFrame)
		cancelAnimationFrame(resizeFrame)
		disposers.forEach((d) => d())
		port.onCursor(id, null)
		port.onFocusRequest(id, null)
		port.detach(id)
	}
}

/**
 * Makes the canvas usable with touch screens by translating touch input into the mouse events that the editor
 * understands: one-finger drag is a mouse drag, a tap a click, a double tap a double click, a long press opens
 * the context menu, and two fingers pan and pinch-zoom. Touch events are used instead of pointer events because
 * preventing their default also suppresses the browser's emulated mouse events.
 */
function touchInput(
	element: HTMLCanvasElement,
	send: (e: InputEvent) => void,
	offset: (p: { clientX: number; clientY: number }) => { offsetX: number; offsetY: number },
): () => void {
	type Point = { x: number; y: number }
	let mode: 'idle' | 'pending' | 'dragging' | 'gesture' = 'idle'
	let start: Point = { x: 0, y: 0 }
	let last: Point = { x: 0, y: 0 }
	let clickCount = 1
	let lastTapTime = 0
	let lastTap: Point = { x: 0, y: 0 }
	let longPress = 0
	let center: Point = { x: 0, y: 0 }
	let distance = 0

	const points = (list: TouchList): Point[] =>
		[...list].map((t) => {
			const o = offset(t)
			return { x: o.offsetX, y: o.offsetY }
		})
	const dist = (a: Point, b: Point) => Math.hypot(a.x - b.x, a.y - b.y)
	const mid = (a: Point, b: Point): Point => ({ x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 })
	const mouse = (type: string, p: Point, buttons: number, detail = 1, button = 0) =>
		send({ type, offsetX: p.x, offsetY: p.y, buttons, detail, button })
	const cancelLongPress = () => {
		clearTimeout(longPress)
		longPress = 0
	}

	const onStart = (e: TouchEvent) => {
		e.preventDefault()
		const touches = points(e.touches)
		if (touches.length === 1 && mode === 'idle') {
			const p = touches[0]
			const now = Date.now()
			clickCount = now - lastTapTime < DOUBLE_TAP_TIME && dist(p, lastTap) < DOUBLE_TAP_DISTANCE ? 2 : 1
			start = last = p
			mode = 'pending'
			element.focus({ preventScroll: true })
			// Lets the editor update hover feedback (e.g. of pins) like a mouse would before pressing
			mouse('mousemove', p, 0)
			longPress = window.setTimeout(() => {
				longPress = 0
				if (mode !== 'pending') return
				mode = 'idle'
				const rect = element.getBoundingClientRect()
				element.dispatchEvent(
					new MouseEvent('contextmenu', { bubbles: true, cancelable: true, clientX: rect.left + start.x, clientY: rect.top + start.y, button: 2 }),
				)
			}, LONG_PRESS_TIME)
		} else if (touches.length >= 2) {
			cancelLongPress()
			if (mode === 'dragging') mouse('mouseup', last, 0)
			mode = 'gesture'
			center = mid(touches[0], touches[1])
			distance = dist(touches[0], touches[1])
		}
	}
	const onMove = (e: TouchEvent) => {
		e.preventDefault()
		const touches = points(e.touches)
		const p = touches[0]
		if (mode === 'pending' && p && dist(p, start) > DRAG_THRESHOLD) {
			cancelLongPress()
			mode = 'dragging'
			mouse('mousedown', start, 1)
			mouse('mousemove', p, 1)
			last = p
		} else if (mode === 'dragging' && p) {
			mouse('mousemove', p, 1)
			last = p
		} else if (mode === 'gesture' && touches.length >= 2) {
			const c = mid(touches[0], touches[1])
			const d = dist(touches[0], touches[1])
			if (distance > 0 && d > 0) send({ type: 'antares-zoom', factor: d / distance, offsetX: center.x, offsetY: center.y })
			send({ type: 'antares-pan', dx: c.x - center.x, dy: c.y - center.y })
			center = c
			distance = d
		}
	}
	const onEnd = (e: TouchEvent) => {
		e.preventDefault()
		if (e.touches.length > 0) return
		cancelLongPress()
		const p = points(e.changedTouches)[0] ?? last
		if (mode === 'pending' && e.type === 'touchend') {
			mouse('mousedown', start, 1, clickCount)
			mouse('mouseup', start, 0, clickCount)
			mouse('click', start, 0, clickCount)
			if (clickCount === 2) {
				mouse('dblclick', start, 0, 2)
				lastTapTime = 0
			} else {
				lastTapTime = Date.now()
				lastTap = start
			}
		} else if (mode === 'dragging') {
			mouse('mouseup', p, 0)
			// Browsers report a click after pressing and releasing on the same element, also after dragging
			mouse('click', p, 0)
		}
		mode = 'idle'
	}

	const opts = { passive: false }
	element.addEventListener('touchstart', onStart, opts)
	element.addEventListener('touchmove', onMove, opts)
	element.addEventListener('touchend', onEnd, opts)
	element.addEventListener('touchcancel', onEnd, opts)
	return () => {
		cancelLongPress()
		element.removeEventListener('touchstart', onStart)
		element.removeEventListener('touchmove', onMove)
		element.removeEventListener('touchend', onEnd)
		element.removeEventListener('touchcancel', onEnd)
	}
}
