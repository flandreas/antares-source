import { useEffect, useState, useSyncExternalStore } from 'react'
import { AlertTriangle, CheckCircle2, Info, X, XCircle } from 'lucide-react'
import { engine } from '../core/engine'
import { updates } from '../core/updates'
import type { Message } from '../core/types'
import { modalCount, useModalCount } from './Dialogs'
import { t } from '../i18n/en/common'

const icons = {
	info: <Info size={16} />,
	success: <CheckCircle2 size={16} />,
	warning: <AlertTriangle size={16} />,
	error: <XCircle size={16} />,
}

export interface ToastAction {
	label: string
	onClick: () => void
}

export interface ToastOptions {
	type?: Message['type']
	title?: string
	text: string
	action?: ToastAction
	duration?: number
}

/** A message with the number of modals open when it arrived. */
type Toast = Message & { depth: number; action?: ToastAction }

type CustomListener = (toast: Toast, duration: number) => void
const customListeners = new Set<CustomListener>()
let customId = -1

/** Shows a non-blocking UI toast, optionally with an inline action button (e.g. Undo). */
export function showToast({ type = 'info', title = '', text, action, duration }: ToastOptions) {
	if (!text && !title) return
	const toast: Toast = { id: customId--, type, title, text, depth: modalCount(), action }
	const ms = duration ?? (type === 'error' ? 8000 : action ? 6000 : 4000)
	customListeners.forEach((l) => l(toast, ms))
}

/**
 * Shows messages reported by the editor as dismissible toasts, at the bottom right of the canvas above the zoom
 * controls. Messages that arrived before the topmost dialog opened stay behind it; newer ones (e.g. about an action
 * in the dialog) are shown above it.
 */
export function Toasts() {
	const [messages, setMessages] = useState<Toast[]>([])
	const depth = useModalCount()

	useEffect(() => {
		const push = (toast: Toast, duration: number) => {
			setMessages((list) => [...list.filter((x) => x.text !== toast.text || x.action !== toast.action).slice(-3), toast])
			window.setTimeout(() => setMessages((list) => list.filter((x) => x.id !== toast.id)), duration)
		}
		const offEngine = engine.onMessage((m) => {
			if (!m.text && !m.title) return
			push({ ...m, depth: modalCount() }, m.type === 'error' ? 8000 : 4000)
		})
		const listener: CustomListener = (toast, duration) => push(toast, duration)
		customListeners.add(listener)
		return () => {
			offEngine()
			customListeners.delete(listener)
		}
	}, [])

	const dismiss = (id: number) => setMessages((list) => list.filter((x) => x.id !== id))

	const render = (list: Toast[]) =>
		list.map((m) => (
			<div key={m.id} className={`toast toast-${m.type}`} role={m.type === 'error' ? 'alert' : 'status'}>
				<span className="toast-icon">{icons[m.type] ?? icons.info}</span>
				<div className="toast-text">
					{m.title && <strong>{m.title}</strong>}
					<span>{m.text}</span>
				</div>
				{m.action && (
					<button
						type="button"
						className="btn btn-sm toast-action"
						onClick={() => {
							dismiss(m.id)
							m.action?.onClick()
						}}
					>
						{m.action.label}
					</button>
				)}
				<button type="button" className="icon-btn" aria-label={t('dismiss')} onClick={() => dismiss(m.id)}>
					<X size={14} />
				</button>
			</div>
		))

	const update = useSyncExternalStore(updates.subscribe, () => updates.state)
	const [updateDismissed, setUpdateDismissed] = useState(false)
	const front = messages.filter((m) => m.depth >= depth)
	const behind = messages.filter((m) => m.depth < depth)
	return (
		<>
			{behind.length > 0 && <div className="toasts behind">{render(behind)}</div>}
			<div className={`toasts${depth > 0 ? ' over-modal' : ''}`} aria-live="polite">
				{/* Stays until used: a new version, or a file of this version that is gone from the server */}
				{update !== 'none' && !(update === 'available' && updateDismissed) && (
					<div className="toast toast-info" role="status">
						<span className="toast-icon">{icons.info}</span>
						<div className="toast-text">
							<span>{update === 'available' ? t('updateAvailable') : t('updateNeeded')}</span>
						</div>
						<button type="button" className="btn btn-sm toast-action" onClick={() => void updates.apply()}>
							{t('reload')}
						</button>
						{update === 'available' && (
							<button type="button" className="icon-btn" aria-label={t('dismiss')} onClick={() => setUpdateDismissed(true)}>
								<X size={14} />
							</button>
						)}
					</div>
				)}
				{render(front)}
			</div>
		</>
	)
}
