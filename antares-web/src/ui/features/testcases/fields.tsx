// Small form controls committing on blur/Enter, styled like the inspector's property rows.
import { createContext, useContext, useEffect, useId, useRef, useState, type ReactNode } from 'react'

/** The id of the label of the enclosing [FieldRow], which names its control. */
const FieldLabel = createContext<string | undefined>(undefined)

export function FieldRow({
	label,
	children,
	inline,
	stacked,
	title,
}: {
	label: string
	children: ReactNode
	inline?: boolean
	stacked?: boolean
	title?: string
}) {
	const id = useId()
	return (
		<div className={`prop-row${inline ? ' inline' : ''}${stacked ? ' stacked' : ''}`} title={title}>
			<span className="prop-label" id={id}>
				{label}
			</span>
			<div className="prop-control">
				<FieldLabel.Provider value={id}>{children}</FieldLabel.Provider>
			</div>
		</div>
	)
}

export function Switch({ checked, disabled, onChange }: { checked: boolean; disabled?: boolean; onChange: (value: boolean) => void }) {
	const labelledBy = useContext(FieldLabel)
	return (
		<label className="switch">
			<input type="checkbox" checked={checked} disabled={disabled} aria-labelledby={labelledBy} onChange={(e) => onChange(e.target.checked)} />
			<span className="switch-track" />
		</label>
	)
}

/**
 * Keeps a local draft while focused; commits on blur, reverts on Escape. [onCommit] returns false if it rejected
 * the draft, which then reverts.
 */
function useDraft(value: string, onCommit: (value: string) => boolean | void, readOnly = false) {
	const [draft, setDraft] = useState(value)
	const [focused, setFocused] = useState(false)
	const reverting = useRef(false)
	// The value when the draft was committed: the draft stays until the engine reports the new value
	const committedOver = useRef<string | null>(null)
	const labelledBy = useContext(FieldLabel)
	useEffect(() => {
		if (value !== committedOver.current) committedOver.current = null
		if (!focused && committedOver.current === null) setDraft(value)
	}, [value, focused])
	return {
		'aria-labelledby': labelledBy,
		value: draft,
		onChange: (e: { target: { value: string } }) => {
			if (!readOnly) setDraft(e.target.value)
		},
		onFocus: () => setFocused(true),
		onBlur: () => {
			setFocused(false)
			if (readOnly) {
				setDraft(value)
				return
			}
			if (reverting.current) {
				reverting.current = false
				setDraft(value)
			} else if (draft !== value) {
				if (onCommit(draft) === false) setDraft(value)
				else committedOver.current = value
			}
		},
		revert: (el: HTMLElement) => {
			reverting.current = true
			el.blur()
		},
	}
}

export function TextField({ value, disabled, onCommit }: { value: string; disabled?: boolean; onCommit: (value: string) => void }) {
	const { revert, ...draft } = useDraft(value, onCommit, !!disabled)
	return (
		<input
			className="input"
			{...draft}
			readOnly={disabled}
			aria-readonly={disabled || undefined}
			onKeyDown={(e) => {
				if (e.key === 'Enter') e.currentTarget.blur()
				if (e.key === 'Escape') revert(e.currentTarget)
			}}
		/>
	)
}

export function TextArea({
	value,
	disabled,
	onCommit,
	rows = 3,
	mono,
	placeholder,
}: {
	value: string
	disabled?: boolean
	onCommit: (value: string) => void
	rows?: number
	mono?: boolean
	placeholder?: string
}) {
	const { revert, ...draft } = useDraft(value, onCommit, !!disabled)
	return (
		<textarea
			className={`input${mono ? ' mono' : ''}`}
			{...draft}
			rows={rows}
			placeholder={placeholder}
			readOnly={disabled}
			aria-readonly={disabled || undefined}
			spellCheck={!mono}
			onKeyDown={(e) => {
				if (e.key === 'Escape') revert(e.currentTarget)
				if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) e.currentTarget.blur()
			}}
		/>
	)
}

export function NumberField({
	value,
	min,
	disabled,
	onCommit,
}: {
	value: number
	min?: number
	disabled?: boolean
	onCommit: (value: number) => void
}) {
	const { revert, ...draft } = useDraft(
		String(value),
		(v) => {
			const n = Number(v)
			if (!Number.isInteger(n) || (min !== undefined && n < min)) return false
			onCommit(n)
		},
		!!disabled,
	)
	return (
		<input
			className="input"
			type="number"
			step={1}
			min={min}
			{...draft}
			readOnly={disabled}
			aria-readonly={disabled || undefined}
			onKeyDown={(e) => {
				if (e.key === 'Enter') e.currentTarget.blur()
				if (e.key === 'Escape') revert(e.currentTarget)
			}}
		/>
	)
}
