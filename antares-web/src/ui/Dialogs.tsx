import { useEffect, useLayoutEffect, useRef, useState, useSyncExternalStore, type ReactNode } from 'react'
import { X } from 'lucide-react'
import { createPortal } from 'react-dom'
import { closeAllMenus, focusActiveCanvas } from './Menu'
import { t } from '../i18n/en/common'

// A small promise-based dialog system: `await dialogs.prompt(...)` from anywhere.

type Render = (close: (value: unknown) => void) => ReactNode

interface OpenDialog {
	id: number
	key?: string
	render: Render
	resolve: (value: unknown) => void
}

let dialogsOpen: OpenDialog[] = []
const pendingKeys = new Set<string>()
const listeners = new Set<() => void>()
let nextId = 0

function emit() {
	listeners.forEach((l) => l())
}

function open<T>(render: Render, key?: string): Promise<T> {
	if (key && dialogsOpen.some((d) => d.key === key)) {
		return Promise.resolve(null as T)
	}
	closeAllMenus()
	return new Promise<T>((resolve) => {
		const dialog: OpenDialog = { id: ++nextId, key, render, resolve: resolve as (v: unknown) => void }
		dialogsOpen = [...dialogsOpen, dialog]
		emit()
	})
}

function close(id: number, value: unknown) {
	const dialog = dialogsOpen.find((d) => d.id === id)
	dialogsOpen = dialogsOpen.filter((d) => d.id !== id)
	emit()
	dialog?.resolve(value)
}

export const dialogs = {
	/** Asks for a text value; resolves to `null` if cancelled. */
	prompt(options: {
		title: string
		/** Explanation shown above the field */
		message?: ReactNode
		label?: string
		initial?: string
		confirmLabel?: string
		placeholder?: string
		validate?: (value: string) => string | null
	}): Promise<string | null> {
		return open((done) => <PromptDialog {...options} done={done} />)
	},

	/** Asks for confirmation; resolves to `true` if confirmed. */
	confirm(options: {
		title: string
		message: ReactNode
		confirmLabel?: string
		cancelLabel?: string
		danger?: boolean
	}): Promise<boolean> {
		return open((done) => (
			<DialogFrame title={options.title} onCancel={() => done(false)}>
				<div className="dialog-body">{options.message}</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={() => done(false)}>
						{options.cancelLabel ?? t('cancel')}
					</button>
					<button
						type="button"
						className={`btn ${options.danger ? 'btn-danger' : 'btn-primary'}`}
						autoFocus
						onClick={() => done(true)}
					>
						{options.confirmLabel ?? t('ok')}
					</button>
				</div>
			</DialogFrame>
		))
	},

	/** Shows custom content; the content calls `done(value)` to close. Pass [key] to prevent duplicate instances. */
	custom<T>(render: (done: (value: T | null) => void) => ReactNode, key?: string): Promise<T | null> {
		return open<T | null>((done) => render(done as (value: T | null) => void), key)
	},

	/**
	 * Loads data asynchronously and shows a singleton dialog keyed by [key].
	 * Duplicate invocations while loading or while already open are ignored.
	 */
	async unique<T>(key: string, load: () => Promise<((done: (value: T | null) => void) => ReactNode) | null>): Promise<T | null> {
		if (pendingKeys.has(key) || dialogsOpen.some((d) => d.key === key)) return null
		pendingKeys.add(key)
		let render: ((done: (value: T | null) => void) => ReactNode) | null = null
		try {
			render = await load()
		} finally {
			pendingKeys.delete(key)
		}
		if (!render) return null
		return open<T | null>((done) => render!(done as (value: T | null) => void), key)
	},
}

/** ---- Modal stack: only the topmost modal takes keyboard input, everything behind it is inert. */

interface Modal {
	el: HTMLElement
	cancel: () => void
}

const modals: Modal[] = []
const inerted = new Set<Element>()
const modalListeners = new Set<() => void>()

/** The number of open modals, re-rendering when it changes. */
export function useModalCount(): number {
	return useSyncExternalStore(
		(l) => {
			modalListeners.add(l)
			return () => modalListeners.delete(l)
		},
		() => modals.length,
	)
}

export const modalCount = () => modals.length

/** Whether a modal dialog or the full-page Projects home is open, so editor shortcuts must not apply. */
export const isModalOpen = () => document.querySelector('.dialog-backdrop, .projects-home') !== null

/**
 * What stays usable while a modal is open: the toasts in front of it, screen-reader announcers (which must still
 * speak), and menus, which open on the page itself, from the modal.
 */
const OVER_MODAL = '.toasts:not(.behind), .sr-only[aria-live], .menu'

/** Re-applies inertness when an element is added next to the kept ones, e.g. the editor that finished loading. */
const inertObserver = new MutationObserver(() => updateInert())

/**
 * Makes everything on the page inert except the topmost modal and [OVER_MODAL]: dialogs are portaled to `<body>`,
 * so this goes down from `<body>` and makes inert each element that contains none of them.
 */
function updateInert() {
	inertObserver.disconnect()
	inerted.forEach((el) => el.removeAttribute('inert'))
	inerted.clear()
	const top = modals.at(-1)?.el
	if (top) {
		const kept: Element[] = [top, ...document.querySelectorAll(OVER_MODAL)]
		const visit = (parent: Element) => {
			inertObserver.observe(parent, { childList: true })
			for (const child of parent.children) {
				if (kept.includes(child) || child.hasAttribute('inert')) continue
				if (kept.some((el) => child.contains(el))) visit(child)
				else {
					child.setAttribute('inert', '')
					inerted.add(child)
				}
			}
		}
		visit(document.body)
	}
	modalListeners.forEach((l) => l())
}

const FOCUSABLE =
	'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"]), [contenteditable="true"]'

/** Keeps Tab focus inside [root], wrapping around at both ends. */
function trapTab(e: KeyboardEvent, root: HTMLElement) {
	const focusable = [...root.querySelectorAll<HTMLElement>(FOCUSABLE)].filter((el) => el.getClientRects().length > 0)
	const active = document.activeElement
	const first = focusable[0]
	const last = focusable.at(-1)
	const outside = !root.contains(active) || !focusable.includes(active as HTMLElement)
	if (!first || !last) {
		e.preventDefault()
	} else if (e.shiftKey && (active === first || outside)) {
		e.preventDefault()
		last.focus()
	} else if (!e.shiftKey && (active === last || outside)) {
		e.preventDefault()
		first.focus()
	}
}

function onModalTab(e: KeyboardEvent) {
	const top = modals.at(-1)
	if (top && e.key === 'Tab') trapTab(e, top.el)
}

/**
 * Escape closes the topmost modal wherever focus is, after controls had the chance to handle it (e.g. cancelling an
 * edit). Menus opened from the dialog handle it before (closing themselves) and stop it.
 */
function onModalEscape(e: KeyboardEvent) {
	const top = modals.at(-1)
	if (!top || e.key !== 'Escape' || e.defaultPrevented) return
	e.preventDefault()
	top.cancel()
}

window.addEventListener('keydown', onModalTab, true)
window.addEventListener('keydown', onModalEscape)
import.meta.hot?.dispose(() => {
	window.removeEventListener('keydown', onModalTab, true)
	window.removeEventListener('keydown', onModalEscape)
	inertObserver.disconnect()
})

/**
 * Makes the element of the returned ref a modal: it receives focus, traps Tab, gets Escape (calling [onCancel])
 * while it is the topmost modal, makes the rest of the app inert, and gives focus back to the opener when closed.
 * Focus goes to an `autoFocus` control, or else to the element with `role="dialog"` inside.
 */
export function useModal<T extends HTMLElement>(onCancel: () => void) {
	const ref = useRef<T>(null)
	const cancel = useRef(onCancel)
	const [opener] = useState(() => document.activeElement)
	useLayoutEffect(() => {
		cancel.current = onCancel
	})
	useLayoutEffect(() => {
		const el = ref.current
		if (!el) return
		closeAllMenus()
		const modal: Modal = { el, cancel: () => cancel.current() }
		modals.push(modal)
		updateInert()
		if (!el.contains(document.activeElement)) el.querySelector<HTMLElement>('[role="dialog"]')?.focus({ preventScroll: true })
		return () => {
			modals.splice(modals.indexOf(modal), 1)
			updateInert()
			// Once the dialog is removed (it stays when React re-runs effects in development), unless focus moved on
			queueMicrotask(() => {
				const focusLost = !document.activeElement || document.activeElement === document.body
				if (el.isConnected || !focusLost) return
				// The opener may be gone, e.g. a menu item; the canvas then takes the keyboard again
				if (opener instanceof HTMLElement && opener.isConnected && !opener.closest('[inert]')) opener.focus({ preventScroll: true })
				else if (modals.length === 0) focusActiveCanvas()
			})
		}
	}, [opener])
	return ref
}

export function DialogFrame({
	title,
	children,
	onCancel,
	wide,
	closable = true,
}: {
	title: string
	children: ReactNode
	onCancel: () => void
	wide?: boolean
	/** Whether the dialog can be dismissed (close button, Escape, clicking outside). */
	closable?: boolean
}) {
	const cancel = () => closable && onCancel()
	const ref = useModal<HTMLDivElement>(cancel)
	// On the page itself, so that dialogs opened from inside the editor's layout (which isolates its stacking) cover
	// everything else, also toasts that were there before
	return createPortal(
		<div ref={ref} className="dialog-backdrop" onPointerDown={(e) => e.target === e.currentTarget && cancel()}>
			<div className={`dialog${wide ? ' dialog-wide' : ''}`} role="dialog" aria-modal="true" aria-label={title} tabIndex={-1}>
				<div className="dialog-header">
					<h2>{title}</h2>
					{closable && (
						<button type="button" className="icon-btn" onClick={onCancel} aria-label={t('close')}>
							<X size={16} />
						</button>
					)}
				</div>
				{children}
			</div>
		</div>,
		document.body,
	)
}

function PromptDialog({
	title,
	message,
	label,
	initial = '',
	confirmLabel,
	placeholder,
	validate,
	done,
}: {
	title: string
	message?: ReactNode
	label?: string
	initial?: string
	confirmLabel?: string
	placeholder?: string
	validate?: (value: string) => string | null
	done: (value: unknown) => void
}) {
	const [value, setValue] = useState(initial)
	const [touched, setTouched] = useState(false)
	const input = useRef<HTMLInputElement>(null)
	useEffect(() => input.current?.select(), [])
	// Names are one line: tabs and other runs of white space become one space
	const name = value.replace(/\s+/g, ' ').trim()
	const error = name === '' ? t('enterName') : (validate?.(name) ?? null)
	const submit = () => {
		setTouched(true)
		if (!error) done(name)
	}
	return (
		<DialogFrame title={title} onCancel={() => done(null)}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					submit()
				}}
			>
				<div className="dialog-body">
					{message && <div className="dialog-message">{message}</div>}
					<label className="field">
						{label && <span className="field-label">{label}</span>}
						<input
							ref={input}
							className="input"
							value={value}
							placeholder={placeholder}
							autoFocus
							onChange={(e) => setValue(e.target.value)}
						/>
					</label>
					{touched && error && <div className="field-error">{error}</div>}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={() => done(null)}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary">
						{confirmLabel ?? t('ok')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}

/** Renders all open dialogs. Mount once near the app root. */
export function DialogHost() {
	const open = useSyncExternalStore(
		(l) => {
			listeners.add(l)
			return () => listeners.delete(l)
		},
		() => dialogsOpen,
	)
	return (
		<>
			{open.map((d) => (
				<div key={d.id}>{d.render((value) => close(d.id, value))}</div>
			))}
		</>
	)
}
