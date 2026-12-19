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

/** The largest zoom step per wheel event, as natural logarithm (20%). */
const ZOOM_STEP = Math.log(1.2)

/** How far (CSS pixels) the pointer may move between press and release for it to still be a click. */
const CLICK_SLOP = 4

const DRAG_THRESHOLD = 8
const DOUBLE_TAP_TIME = 350
const DOUBLE_TAP_DISTANCE = 24
const LONG_PRESS_TIME = 550

/** When Tab was last pressed, to show the canvas focus ring only for keyboard focus. */
let lastTabAt = -Infinity
if (typeof window !== 'undefined') {
	window.addEventListener('keydown', (e) => e.key === 'Tab' && (lastTabAt = performance.now()), { capture: true })
}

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
	const metrics = (): CanvasMetrics => {
		const rect = element.getBoundingClientRect()
		const insets = options.insets?.() ?? { top: 0, left: 0 }
		// From the layout, unaffected by transitions that scale the canvas (see useDiveTransition)
		const parent = element.offsetParent?.getBoundingClientRect()
		return {
			cssWidth: rect.width,
			cssHeight: rect.height,
			dpr: window.devicePixelRatio || 1,
			topInset: insets.top,
			leftInset: insets.left,
			pageLeft: (parent?.left ?? 0) + element.offsetLeft,
			pageTop: (parent?.top ?? 0) + element.offsetTop,
		}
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
		if (pendingMove) {
			port.input(id, pendingMove)
			pointer = { x: pendingMove.offsetX ?? 0, y: pendingMove.offsetY ?? 0 }
		}
		pendingMove = null
	}
	// Where the editor last saw the pointer: it acts on hover state, so a press elsewhere (e.g. a tap, or a click
	// without moving first) is preceded by a move there
	let pointer: { x: number; y: number } | null = null
	const send = (event: InputEvent) => {
		flushMove()
		if (event.type === 'mousedown' && event.offsetX !== undefined && (pointer?.x !== event.offsetX || pointer?.y !== event.offsetY)) {
			port.input(id, { ...event, type: 'mousemove', buttons: 0 })
		}
		if (event.offsetX !== undefined && event.offsetY !== undefined) pointer = { x: event.offsetX, y: event.offsetY }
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

	// The cursor the editor asks for, unless the hand tool (Space) shows its own
	let engineCursor = 'default'
	// Space + drag pans like in Figma: while Space is held, the editor doesn't see the mouse
	let spaceHeld = false
	let handPan: { x: number; y: number } | null = null
	// A click ending a hand pan isn't one for the editor
	let swallowClick = false
	const showCursor = () => {
		element.style.cursor = handPan ? 'grabbing' : spaceHeld ? 'grab' : engineCursor
	}

	on('mousemove', (e) => {
		if (handPan) {
			send({ type: 'antares-pan', dx: e.clientX - handPan.x, dy: e.clientY - handPan.y })
			handPan = { x: e.clientX, y: e.clientY }
			return
		}
		pendingMove = mouse(e)
		moveFrame ||= requestAnimationFrame(flushMove)
		// Hovering focuses the canvas like on the desktop, where interactions such as connecting pins need the focus
		if (document.activeElement !== element && !isTypingTarget(document.activeElement)) element.focus({ preventScroll: true })
	})
	// The editor expects clicks like on the desktop: only when the pointer didn't move between press and release.
	// Browsers also report a click after a drag, which tools that work with clicks would take as one more point.
	let pressedAt: { x: number; y: number } | null = null
	on('mousedown', (e) => {
		pressedAt = { x: e.clientX, y: e.clientY }
		swallowClick = false
		// Focused before the editor gets the press: a text field losing the focus (inspector, inline text editor)
		// commits its edit to the component that is still selected, and connecting pins needs the focus already
		// while hovering, so the editor sees the pointer again (see [send])
		if (document.activeElement !== element) {
			element.focus({ preventScroll: true })
			pointer = null
		}
		if (spaceHeld && e.button === 0) {
			handPan = { x: e.clientX, y: e.clientY }
			showCursor()
		}
	})
	const dragged = (e: MouseEvent) => pressedAt !== null && Math.hypot(e.clientX - pressedAt.x, e.clientY - pressedAt.y) > CLICK_SLOP
	for (const type of ['mousedown', 'mouseup', 'click', 'dblclick', 'mouseleave'] as const) {
		on(type, (e) => {
			if (handPan) {
				if (type === 'mouseup') {
					handPan = null
					swallowClick = true
					showCursor()
				}
				return
			}
			if ((type === 'click' || type === 'dblclick') && (swallowClick || dragged(e))) return
			send(mouse(e))
		})
	}
	// Keep receiving mouse events while dragging outside the canvas, so drags always end cleanly
	on('pointerdown', (e) => {
		if (e.pointerType === 'mouse') element.setPointerCapture(e.pointerId)
	})

	for (const type of ['keydown', 'keyup'] as const) {
		on(type, (e) => {
			if (CANVAS_KEYS.has(e.key) && !e.metaKey && !e.ctrlKey) e.preventDefault()
			// While simulating, Space operates the part with the keyboard focus (see CanvasArea), not the hand tool
			if (e.key === ' ' && element.dataset.partFocus !== undefined) return
			if (e.key === ' ' && spaceHeld !== (type === 'keydown')) {
				spaceHeld = type === 'keydown'
				showCursor()
			}
			send({ type: e.type, key: e.key, code: e.code, repeat: e.repeat, ...modifiers(e) })
		})
	}
	// The focus ring shows only when the focus arrived with Tab, not while the canvas is used with mouse and shortcuts
	on('focus', () => {
		if (performance.now() - lastTabAt < 100) element.dataset.focusRing = ''
		port.focus(id, true)
	})
	on('blur', () => {
		spaceHeld = false
		showCursor()
		delete element.dataset.focusRing
		port.focus(id, false)
	})
	on('pointerdown', () => delete element.dataset.focusRing)

	// Browser conventions for the wheel: scroll pans, pinch (ctrlKey) or ⌘/Ctrl + scroll zooms at the pointer
	const wheelDelta = (e: WheelEvent) => {
		const scale = e.deltaMode === 1 ? 16 : e.deltaMode === 2 ? 400 : 1
		return { dx: e.deltaX * scale, dy: e.deltaY * scale }
	}
	// Pinch gestures send many small deltas; a mouse wheel notch sends ~100 at once, which counts as one step
	const zoom = (e: WheelEvent) =>
		send({ type: 'antares-zoom', factor: Math.exp(-Math.max(-ZOOM_STEP, Math.min(ZOOM_STEP, wheelDelta(e).dy * 0.01))), ...offset(e) })
	on(
		'wheel',
		(e) => {
			e.preventDefault()
			const { dx, dy } = wheelDelta(e)
			if (e.ctrlKey || e.metaKey) zoom(e)
			else if (e.shiftKey && dx === 0) send({ type: 'antares-pan', dx: -dy, dy: 0 })
			else send({ type: 'antares-pan', dx: -dx, dy: -dy })
		},
		{ passive: false },
	)
	// A pinch over the controls floating on the canvas (tool strip, zoom controls, tabs, text editor) zooms the
	// canvas too, never the whole page
	const area = element.parentElement
	if (area) {
		const onAreaWheel = (e: WheelEvent) => {
			if (e.target === element || !(e.ctrlKey || e.metaKey) || getComputedStyle(element).visibility === 'hidden') return
			e.preventDefault()
			zoom(e)
		}
		area.addEventListener('wheel', onAreaWheel, { passive: false })
		disposers.push(() => area.removeEventListener('wheel', onAreaWheel))
	}

	let dragInside = false
	for (const type of ['dragenter', 'dragover', 'drop', 'dragleave'] as const) {
		on(type, (e) => {
			const types = [...(e.dataTransfer?.types ?? [])]
			if (type !== 'dragleave' && options.acceptDrop?.(types)) e.preventDefault()
			dragInside = type === 'dragenter' || type === 'dragover'
			send({ type, ...offset(e), dataTransfer: { types } })
		})
	}
	// A drag cancelled over the canvas (Escape, or released outside the window) ends without a dragleave here, which
	// would leave the editor's placement preview behind
	const onDragEnd = () => {
		if (!dragInside) return
		dragInside = false
		send({ type: 'dragleave', offsetX: -1, offsetY: -1, dataTransfer: { types: [] } })
	}
	document.addEventListener('dragend', onDragEnd, true)
	disposers.push(() => document.removeEventListener('dragend', onDragEnd, true))

	// Safari reports trackpad pinches as gesture events instead of ctrl + wheel
	let gestureScale = 1
	const onGesture = (e: Event) => {
		e.preventDefault()
		const gesture = e as GestureEvent
		if (touching()) return // touch screens pinch with touch events (see touchInput)
		if (e.type === 'gesturestart') gestureScale = 1
		else if (gesture.scale > 0) {
			send({ type: 'antares-zoom', factor: gesture.scale / gestureScale, ...offset(gesture) })
			gestureScale = gesture.scale
		}
	}
	for (const type of ['gesturestart', 'gesturechange']) {
		element.addEventListener(type, onGesture)
		disposers.push(() => element.removeEventListener(type, onGesture))
	}

	const touching = touchInput(element, send, offset, () => engineCursor, disposers)

	port.onCursor(id, (cursor) => {
		engineCursor = cursor
		showCursor()
	})
	// The engine asks for the focus after input on the canvas (e.g. a drop); the user may have moved it since, e.g. to the
	// component search, which keeps it
	port.onFocusRequest(id, () => {
		const active = document.activeElement
		if (!active || active === document.body || active === element || active instanceof HTMLCanvasElement) element.focus({ preventScroll: true })
	})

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

/** Safari's trackpad pinch event (not in TypeScript's DOM types). */
interface GestureEvent extends UIEvent {
	readonly scale: number
	readonly clientX: number
	readonly clientY: number
}

/**
 * Makes the canvas usable with touch screens by translating touch input into the mouse events that the editor
 * understands: one-finger drag on empty canvas pans, on a part (or with a drawing tool) it is a mouse drag; a tap is
 * a click, a double tap a double click, a long press opens the context menu, and two fingers pan and pinch-zoom.
 * Touch events are used instead of pointer events because preventing their default also suppresses the browser's
 * emulated mouse events. Whether the finger is over a part is known from the cursor the editor shows there
 * ([cursor]: `default` over empty canvas with the selection tool). Returns whether fingers are on the canvas.
 */
function touchInput(
	element: HTMLCanvasElement,
	send: (e: InputEvent) => void,
	offset: (p: { clientX: number; clientY: number }) => { offsetX: number; offsetY: number },
	cursor: () => string,
	disposers: Array<() => void>,
): () => boolean {
	type Point = { x: number; y: number }
	let mode: 'idle' | 'pending' | 'dragging' | 'panning' | 'gesture' = 'idle'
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
		send({ type, offsetX: p.x, offsetY: p.y, buttons, detail, button, touch: true })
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
			if (cursor() === 'default') {
				mode = 'panning'
				send({ type: 'antares-pan', dx: p.x - start.x, dy: p.y - start.y })
			} else {
				mode = 'dragging'
				mouse('mousedown', start, 1)
				mouse('mousemove', p, 1)
			}
			last = p
		} else if (mode === 'panning' && p) {
			send({ type: 'antares-pan', dx: p.x - last.x, dy: p.y - last.y })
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
			// No click after a drag, see CLICK_SLOP
			mouse('mouseup', p, 0)
		}
		mode = 'idle'
	}

	const opts = { passive: false }
	element.addEventListener('touchstart', onStart, opts)
	element.addEventListener('touchmove', onMove, opts)
	element.addEventListener('touchend', onEnd, opts)
	element.addEventListener('touchcancel', onEnd, opts)
	disposers.push(() => {
		cancelLongPress()
		element.removeEventListener('touchstart', onStart)
		element.removeEventListener('touchmove', onMove)
		element.removeEventListener('touchend', onEnd)
		element.removeEventListener('touchcancel', onEnd)
	})
	return () => mode !== 'idle'
}
