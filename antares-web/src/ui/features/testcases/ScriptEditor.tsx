import { useEffect, useRef, useState } from 'react'
import { Maximize2 } from 'lucide-react'
import { DialogFrame, dialogs } from '../../Dialogs'
import type { ScriptError } from './api'
import { t } from '../../../i18n/en/tests'

/** [text] with `quoted` parts in a code font, for help texts. */
export function CodeText({ text }: { text: string }) {
	return <>{text.split('`').map((part, i) => (i % 2 ? <code key={i}>{part}</code> : part))}</>
}

interface ScriptEditorProps {
	/** The stored script */
	value: string
	/** Stores the edited script (called on blur, Ctrl/Cmd+Enter or when the large editor is saved) */
	onCommit: (script: string) => void
	/** Called with the text while it is edited, before it is committed */
	onDraft?: (script: string) => void
	/** Parses the script, returning the first error */
	check?: (script: string) => Promise<ScriptError | null>
	readOnly?: boolean
	/** Visible lines */
	rows?: number
	placeholder?: string
	/** Whether [placeholder] is an example: marked as such, with an action to insert it into an empty script */
	example?: boolean
	/** Title of the large editor dialog */
	title: string
	/** Help shown below the large editor */
	help?: React.ReactNode
	label?: string
}

/** A monospace script editor with line numbers and live error reporting, committing like other property fields. */
export function ScriptEditor(props: ScriptEditorProps) {
	const { value, onCommit, onDraft, readOnly, title, placeholder } = props
	const [text, setTextState] = useState(value)
	const setText = (script: string) => {
		setTextState(script)
		onDraft?.(script)
	}
	const [focused, setFocused] = useState(false)
	const reverted = useRef(false)
	// The stored script when the last edit was committed: shown until the engine reports the new one, not reverted to
	const committedOver = useRef<string | null>(null)
	useEffect(() => {
		if (value !== committedOver.current) committedOver.current = null
		if (!focused && committedOver.current === null) setTextState(value)
	}, [value, focused])

	const commit = (script: string) => {
		if (script === value) return
		committedOver.current = value
		onCommit(script)
	}

	const openLarge = async () => {
		const result = await dialogs.custom<string>((done) => <LargeScriptEditor {...props} initial={text} done={done} />)
		if (result !== null) {
			setText(result)
			commit(result)
		}
	}

	const canInsert = props.example && !readOnly && !!placeholder && !text.trim()

	return (
		<div className="script-field">
			<div className="script-field-header">
				{props.label && <span className="prop-label">{props.label}</span>}
				<span className="script-field-spacer" />
				{canInsert && (
					<button
						type="button"
						className="link-btn script-insert"
						onClick={() => {
							setText(placeholder)
							commit(placeholder)
						}}
					>
						{t('insertExample')}
					</button>
				)}
				<button type="button" className="icon-btn small" title={t('openLarger', title)} onClick={() => void openLarge()}>
					<Maximize2 size={13} />
				</button>
			</div>
			<CodeArea
				text={text}
				onChange={setText}
				check={props.check}
				readOnly={readOnly}
				rows={props.rows ?? 8}
				placeholder={placeholder}
				placeholderTag={props.example ? t('example') : undefined}
				onFocus={() => setFocused(true)}
				onBlur={() => {
					setFocused(false)
					if (reverted.current) reverted.current = false
					else commit(text)
				}}
				onRevert={() => {
					reverted.current = true
					setText(value)
				}}
			/>
		</div>
	)
}

function LargeScriptEditor(props: ScriptEditorProps & { initial: string; done: (value: string | null) => void }) {
	const [text, setText] = useState(props.initial)
	return (
		<DialogFrame title={props.title} onCancel={() => props.done(null)} wide>
			<div className="dialog-body script-dialog-body">
				<CodeArea
					text={text}
					onChange={setText}
					check={props.check}
					readOnly={props.readOnly}
					rows={22}
					placeholder={props.placeholder}
					placeholderTag={props.example ? t('example') : undefined}
					autoFocus
				/>
				{props.help && <div className="script-help">{props.help}</div>}
			</div>
			<div className="dialog-actions">
				{props.readOnly ? (
					<button type="button" className="btn btn-primary" onClick={() => props.done(null)}>
						{t('close')}
					</button>
				) : (
					<>
						<button type="button" className="btn" onClick={() => props.done(null)}>
							{t('cancel')}
						</button>
						<button type="button" className="btn btn-primary" onClick={() => props.done(text)}>
							{t('apply')}
						</button>
					</>
				)}
			</div>
		</DialogFrame>
	)
}

interface CodeAreaProps {
	text: string
	onChange: (text: string) => void
	check?: (script: string) => Promise<ScriptError | null>
	readOnly?: boolean
	rows: number
	placeholder?: string
	/** Labels a shown placeholder, e.g. as example */
	placeholderTag?: string
	autoFocus?: boolean
	onFocus?: () => void
	onBlur?: () => void
	onRevert?: () => void
}

/** The first error of [text] according to [check]; keeps the previous error while the engine checks a change. */
function useScriptError(check: CodeAreaProps['check'], text: string): ScriptError | null {
	const [error, setError] = useState<ScriptError | null>(null)
	useEffect(() => {
		if (!check || !text.trim()) {
			setError(null)
			return
		}
		let current = true
		void check(text).then((e) => current && setError(e))
		return () => {
			current = false
		}
	}, [check, text])
	return error
}

/** A textarea with a line number gutter; marks the line of the first syntax error. */
function CodeArea({ text, onChange, check, readOnly, rows, placeholder, placeholderTag, autoFocus, onFocus, onBlur, onRevert }: CodeAreaProps) {
	const area = useRef<HTMLTextAreaElement>(null)
	const gutter = useRef<HTMLDivElement>(null)
	const reverting = useRef(false)
	const error = useScriptError(check, text)
	const lines = Math.max(text.split('\n').length, rows)

	const syncScroll = () => {
		if (gutter.current && area.current) gutter.current.scrollTop = area.current.scrollTop
	}

	const goToError = () => {
		const el = area.current
		if (!el || !error || error.row < 1) return
		const offsets = text.split('\n').slice(0, error.row - 1)
		const pos = offsets.reduce((sum, l) => sum + l.length + 1, 0) + Math.max(0, error.column - 1)
		el.focus()
		el.setSelectionRange(pos, pos)
	}

	return (
		<div className={`code-area${error ? ' has-error' : ''}${readOnly ? ' readonly' : ''}`}>
			<div className="code-editor" style={{ height: `calc(${rows} * var(--code-line) + 10px)` }}>
				<div className="code-gutter" ref={gutter} aria-hidden="true">
					{Array.from({ length: lines }, (_, i) => (
						<div key={i} className={error?.row === i + 1 ? 'error-line' : undefined}>
							{i + 1}
						</div>
					))}
				</div>
				<textarea
					ref={area}
					className="code-text"
					value={text}
					readOnly={readOnly}
					aria-readonly={readOnly || undefined}
					spellCheck={false}
					autoCapitalize="off"
					autoComplete="off"
					wrap="off"
					placeholder={placeholder}
					autoFocus={autoFocus}
					onScroll={syncScroll}
					onChange={(e) => {
						if (!readOnly) onChange(e.target.value)
					}}
					onFocus={onFocus}
					onBlur={() => {
						if (reverting.current) {
							reverting.current = false
							onRevert?.()
						}
						onBlur?.()
					}}
					onKeyDown={(e) => {
						const el = e.currentTarget
						if (e.key === 'Tab' && !e.shiftKey && !readOnly) {
							e.preventDefault()
							const { selectionStart: s, selectionEnd: end } = el
							onChange(text.slice(0, s) + '\t' + text.slice(end))
							requestAnimationFrame(() => el.setSelectionRange(s + 1, s + 1))
						}
						if (e.key === 'Escape' && onRevert) {
							e.stopPropagation()
							reverting.current = true
							el.blur()
						}
						if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) el.blur()
					}}
				/>
				{placeholderTag && placeholder && !text && (
					<span className="code-placeholder-tag" aria-hidden="true">
						{placeholderTag}
					</span>
				)}
			</div>
			{error && (
				<button type="button" className="code-error" onClick={goToError} title={t('goToError')}>
					{error.row > 0 && <span className="code-error-pos">{t('line', error.row)}</span>}
					<span>{error.message}</span>
				</button>
			)}
		</div>
	)
}
