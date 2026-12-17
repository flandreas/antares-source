import { useEffect, useState } from 'react'
import { AlertTriangle, CheckCircle2, Info, X, XCircle } from 'lucide-react'
import { engine } from '../core/engine'
import type { Message } from '../core/types'
import { modalCount, useModalCount } from './Dialogs'

const icons = {
	info: <Info size={16} />,
	success: <CheckCircle2 size={16} />,
	warning: <AlertTriangle size={16} />,
	error: <XCircle size={16} />,
}

/** A message with the number of modals open when it arrived. */
type Toast = Message & { depth: number }

/**
 * Shows messages reported by the editor as dismissible toasts, at the bottom right of the canvas above the zoom
 * controls. Messages that arrived before the topmost dialog opened stay behind it; newer ones (e.g. about an action
 * in the dialog) are shown above it.
 */
export function Toasts() {
	const [messages, setMessages] = useState<Toast[]>([])
	const depth = useModalCount()

	useEffect(
		() =>
			engine.onMessage((m) => {
				if (!m.text && !m.title) return
				setMessages((list) => [...list.filter((x) => x.text !== m.text).slice(-3), { ...m, depth: modalCount() }])
				window.setTimeout(
					() => setMessages((list) => list.filter((x) => x.id !== m.id)),
					m.type === 'error' ? 8000 : 4000,
				)
			}),
		[],
	)

	const render = (list: Toast[]) =>
		list.map((m) => (
			<div key={m.id} className={`toast toast-${m.type}`} role={m.type === 'error' ? 'alert' : 'status'}>
				<span className="toast-icon">{icons[m.type] ?? icons.info}</span>
				<div className="toast-text">
					{m.title && <strong>{m.title}</strong>}
					<span>{m.text}</span>
				</div>
				<button
					type="button"
					className="icon-btn"
					aria-label="Dismiss"
					onClick={() => setMessages((list) => list.filter((x) => x.id !== m.id))}
				>
					<X size={14} />
				</button>
			</div>
		))

	const front = messages.filter((m) => m.depth >= depth)
	const behind = messages.filter((m) => m.depth < depth)
	return (
		<>
			{behind.length > 0 && <div className="toasts behind">{render(behind)}</div>}
			<div className={`toasts${depth > 0 ? ' over-modal' : ''}`} aria-live="polite">
				{render(front)}
			</div>
		</>
	)
}
