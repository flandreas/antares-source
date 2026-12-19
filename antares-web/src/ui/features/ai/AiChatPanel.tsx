// The chat panel of the circuit assistant (desktop: AiChatPanelSwing), docked at the right of the circuit canvas.
import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react'
import { AlertCircle, ArrowUp, Eye, EyeOff, Loader2, MessageSquareText, Settings2, Square, SquarePen, X } from 'lucide-react'
import { anchorLinkAt, blockedImageAt, followAnchor, loadBlockedImage, markdownToHtml } from '../docs/markdown'
import { chat, useAiInfo, useChat, type ChatEntry } from './chat'
import { aiSettings } from './openRouter'
import { t } from '../../../i18n/en/aiPanel'

export function AiChatPanel() {
	const { busy, entries } = useChat()
	const [settingsOpen, setSettingsOpen] = useState(() => !aiSettings.apiKey())
	const [draft, setDraft] = useState('')
	const [model, setModel] = useState(aiSettings.model)
	const input = useRef<HTMLTextAreaElement>(null)
	const transcript = useRef<HTMLDivElement>(null)
	const info = useAiInfo()
	const shownModel = model || info?.defaultModel || ''

	const focusInput = () => requestAnimationFrame(() => input.current?.focus())

	useEffect(() => {
		if (!busy) focusInput()
	}, [busy])

	useLayoutEffect(() => {
		const el = transcript.current
		if (el) el.scrollTop = el.scrollHeight
	}, [entries, busy])

	// Grow the prompt field with its content, up to a limit
	useLayoutEffect(() => {
		const el = input.current
		if (!el) return
		el.style.height = 'auto'
		el.style.height = `${Math.min(el.scrollHeight, 160)}px`
	}, [draft])

	const send = () => {
		if (busy || !draft.trim()) return
		const text = draft
		setDraft('')
		void chat.send(text)
	}

	return (
		<section
			className="ai-panel"
			aria-label={t('title')}
			// Keep the browser's own menu for copying text instead of the canvas context menu
			onContextMenu={(e) => e.stopPropagation()}
		>
			<header className="ai-header">
				<MessageSquareText size={15} className="ai-header-icon" />
				<span className="ai-title">{t('title')}</span>
				<span className="ai-model truncate" title={t('model', shownModel)}>
					{shownModel}
				</span>
				<span className="ai-spacer" />
				<button
					type="button"
					className="icon-btn small"
					title={t('newConversationHint')}
					aria-label={t('newConversation')}
					disabled={entries.length === 0 && !busy}
					onClick={() => {
						chat.clear()
						focusInput()
					}}
				>
					<SquarePen size={14} />
				</button>
				<button
					type="button"
					className={`icon-btn small${settingsOpen ? ' pressed' : ''}`}
					title={t('settingsHint')}
					aria-label={t('settings')}
					aria-expanded={settingsOpen}
					onClick={() => setSettingsOpen(!settingsOpen)}
				>
					<Settings2 size={14} />
				</button>
				<button type="button" className="icon-btn small" title={t('close')} aria-label={t('close')} onClick={() => chat.setOpen(false)}>
					<X size={15} />
				</button>
			</header>

			{settingsOpen && (
				<AiSettings
					model={model}
					defaultModel={info?.defaultModel ?? ''}
					onModel={(value) => {
						setModel(value)
						aiSettings.setModel(value)
					}}
					onDone={() => {
						setSettingsOpen(false)
						focusInput()
					}}
				/>
			)}

			<div ref={transcript} className="ai-transcript" aria-live="polite">
				{entries.length === 0 ? (
					<div className="ai-intro">
						<p>{t('intro')}</p>
						<div className="ai-examples">
							{info?.examples.map((example) => (
								<button
									key={example.name}
									type="button"
									className="ai-example"
									title={example.prompt}
									onClick={() => {
										setDraft(example.prompt)
										focusInput()
									}}
								>
									{example.name}
								</button>
							))}
						</div>
					</div>
				) : (
					entries.map((entry) => <Entry key={entry.id} entry={entry} />)
				)}
				{busy && (
					<div className="ai-thinking">
						<Loader2 size={14} className="ai-spin" /> {t('thinking')}
					</div>
				)}
			</div>

			<form
				className="ai-composer"
				onSubmit={(e) => {
					e.preventDefault()
					send()
				}}
			>
				<textarea
					ref={input}
					className="ai-input"
					rows={2}
					value={draft}
					disabled={busy}
					placeholder={t('placeholder')}
					aria-label={t('message')}
					onChange={(e) => setDraft(e.target.value)}
					onKeyDown={(e) => {
						if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
							e.preventDefault()
							send()
						}
					}}
				/>
				<div className="ai-composer-bar">
					<span className="ai-composer-hint">{t('composerHint')}</span>
					{busy ? (
						<button type="button" className="btn btn-sm" onClick={() => chat.stop()} title={t('stopHint')}>
							<Square size={11} fill="currentColor" /> {t('stop')}
						</button>
					) : (
						<button type="submit" className="btn btn-sm btn-primary" disabled={!draft.trim()} title={t('sendHint')}>
							<ArrowUp size={14} /> {t('send')}
						</button>
					)}
				</div>
			</form>
		</section>
	)
}

function Entry({ entry }: { entry: ChatEntry }) {
	const html = useMemo(() => (entry.role === 'assistant' ? markdownToHtml(entry.text) : ''), [entry])
	switch (entry.role) {
		case 'user':
			return (
				<div className="ai-msg user">
					<div className="ai-bubble">{entry.text}</div>
				</div>
			)
		case 'assistant':
			return (
				<div
					className="ai-msg assistant markdown"
					onClick={(e) => {
						const anchor = anchorLinkAt(e.target)
						if (blockedImageAt(e.target)) {
							// Not also opening a link around the image
							e.preventDefault()
							loadBlockedImage(e.target)
						} else if (anchor) {
							// In-page links scroll the answer; following them would navigate the editor
							e.preventDefault()
							followAnchor(anchor, e.currentTarget)
						}
					}}
					dangerouslySetInnerHTML={{ __html: html }}
				/>
			)
		case 'error':
			return (
				<div className="ai-msg error" role="alert">
					<AlertCircle size={14} className="ai-msg-icon" />
					<span>{entry.text}</span>
				</div>
			)
		case 'info':
			return <div className="ai-msg info">{entry.text}</div>
	}
}

/** The OpenRouter API key and model, stored only in this browser. */
function AiSettings({
	model,
	defaultModel,
	onModel,
	onDone,
}: {
	model: string
	defaultModel: string
	onModel: (value: string) => void
	onDone: () => void
}) {
	const [key, setKey] = useState(aiSettings.apiKey)
	const [visible, setVisible] = useState(false)
	return (
		<div className="ai-settings">
			<label className="ai-field">
				<span>{t('apiKey')}</span>
				<div className="ai-key">
					<input
						className="input"
						type={visible ? 'text' : 'password'}
						value={key}
						placeholder="sk-or-…"
						autoComplete="off"
						spellCheck={false}
						autoFocus={!key}
						onChange={(e) => {
							setKey(e.target.value)
							aiSettings.setApiKey(e.target.value)
						}}
					/>
					<button
						type="button"
						className="icon-btn small"
						title={visible ? t('hideKey') : t('showKey')}
						aria-label={visible ? t('hideKey') : t('showKey')}
						onClick={() => setVisible(!visible)}
					>
						{visible ? <EyeOff size={14} /> : <Eye size={14} />}
					</button>
				</div>
			</label>
			<label className="ai-field">
				<span>{t('modelLabel')}</span>
				<input
					className="input"
					value={model}
					placeholder={defaultModel}
					spellCheck={false}
					onChange={(e) => onModel(e.target.value)}
				/>
			</label>
			<p className="ai-privacy">
				{t('privacy')}{' '}
				<a href="https://openrouter.ai/keys" target="_blank" rel="noopener noreferrer">
					{t('getKey')}
				</a>
			</p>
			<div className="ai-settings-actions">
				{key && (
					<button
						type="button"
						className="btn btn-sm btn-ghost"
						onClick={() => {
							setKey('')
							aiSettings.setApiKey('')
						}}
					>
						{t('removeKey')}
					</button>
				)}
				<button type="button" className="btn btn-sm" onClick={onDone}>
					{t('done')}
				</button>
			</div>
		</div>
	)
}
