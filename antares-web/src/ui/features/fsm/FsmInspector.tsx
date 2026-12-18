import { useEffect, useRef, useState } from 'react'
import { engine } from '../../../core/engine'
import type { PropertyDescriptor } from '../../../core/types'
import type { DocumentEditorProps } from '../registry'
import { fsmApi, useFsmProperties, useFsmState } from './api'
import { t } from '../../../i18n/en/fsmEditor'

const groupLabels: Record<string, () => string> = {
	general: () => t('groupGeneral'),
	documentation: () => t('groupDocumentation'),
	appearance: () => t('groupAppearance'),
}

/** Properties of the selected states/transitions, or of the state machine (FSM*BeanInfo). */
export function FsmInspector({ state }: DocumentEditorProps) {
	const sheet = useFsmProperties()
	const fsm = useFsmState()
	if (!sheet || !fsm) return null

	const editable = sheet.editable && !!state.document?.editable
	const ordered = sheet.properties.filter((p) => p.key !== 'id')
	const groups = new Map<string, PropertyDescriptor[]>()
	for (const p of ordered) {
		if (!groups.has(p.group)) groups.set(p.group, [])
		groups.get(p.group)!.push(p)
	}
	const beanKey = `${sheet.title}|${sheet.subtitle}`
	const single = fsm.selectionCount === 1
	const value = (key: string) => sheet.properties.find((p) => p.key === key)?.value
	const stateNumber = value('stateNumber')
	const isState = single && stateNumber !== undefined
	const isTransition = single && value('condition') !== undefined
	// The component id (the sheet's subtitle) means nothing to users; a state is known by its number and name
	const kind = !single ? t('selection') : isState ? t('state', String(stateNumber)) : sheet.title
	const subtitle = isState ? String(value('name') ?? '') : ''

	return (
		<>
			{/* Without a selection, the inspector header already names the state machine */}
			{!sheet.isCircuit && (
				<div className="fsm-inspector-title">
					<span>{kind}</span>
					{subtitle && <span className="inspector-sub">{subtitle}</span>}
				</div>
			)}
			{ordered.length === 0 && <div className="empty-small">{t('noCommonProperties')}</div>}
			{[...groups].map(([group, props]) => (
				<section key={group} className="prop-group">
					<h3>{groupLabels[group]?.() ?? group}</h3>
					{props.map((p) => (
						<FsmPropertyRow key={`${beanKey}|${p.key}`} property={p} editable={editable} />
					))}
				</section>
			))}
			{sheet.isCircuit && (
				<section className="prop-group tips">
					<h3>{t('summary', fsm.states, fsm.transitions)}</h3>
					<ul>
						<li>{t('initialStateHint')}</li>
						<ConditionHint />
						<OutputHint />
						<li>{t('bendHint')}</li>
					</ul>
				</section>
			)}
			{/* The syntax help stays in view while a condition or output is edited */}
			{(isState || isTransition) && (
				<section className="prop-group tips">
					<h3>{t('syntax')}</h3>
					<ul>
						{isTransition && <ConditionHint />}
						<OutputHint />
					</ul>
				</section>
			)}
		</>
	)
}

const ConditionHint = () => <li>{t('conditionHint')}</li>
const OutputHint = () => <li>{t('outputHint')}</li>

/** Properties whose text the engine checks while it is typed. */
const CHECKED = new Set(['condition', 'output'])

function FsmPropertyRow({ property: p, editable }: { property: PropertyDescriptor; editable: boolean }) {
	const readOnly = !editable || p.type === 'readonly'
	const id = `fsm-prop-${p.key}`
	const control = (() => {
		if (p.type === 'choice' && p.choices && !readOnly) {
			return (
				<select
					id={id}
					className="input select"
					value={p.value === null ? '' : String(p.value)}
					onChange={(e) => fsmApi.setProperty(p.key, e.target.value)}
				>
					{p.choices.map((c) => (
						<option key={c.id} value={c.id}>
							{c.label}
						</option>
					))}
				</select>
			)
		}
		if (readOnly && p.type !== 'multiline' && p.type !== 'text') {
			return <div className="prop-static">{String(p.value ?? '—')}</div>
		}
		return <FsmTextField id={id} property={p} readOnly={readOnly} />
	})()

	return (
		<div className={`prop-row${p.type === 'multiline' ? ' stacked' : ''}`}>
			<label htmlFor={id} className="prop-label" title={p.label}>
				{p.label}
			</label>
			<div className="prop-control">{control}</div>
		</div>
	)
}

/** A text or integer field that commits on blur or Enter, and reverts on Escape. */
function FsmTextField({ id, property: p, readOnly }: { id: string; property: PropertyDescriptor; readOnly: boolean }) {
	const external = p.value === null || p.value === undefined ? '' : String(p.value)
	const [value, setValue] = useState(external)
	const [focused, setFocused] = useState(false)
	const reverting = useRef(false)
	useEffect(() => {
		if (!focused) setValue(external)
	}, [external, focused])

	const numeric = p.type === 'integer' || p.type === 'number'
	const checked = CHECKED.has(p.key) && !readOnly ? p.key : null
	const error = useCheck(checked, value)
	const commit = () => {
		if (reverting.current) {
			reverting.current = false
			setValue(external)
			return
		}
		if (value === external) return
		if (numeric) {
			const n = Number(value)
			const invalid =
				value.trim() === '' ||
				Number.isNaN(n) ||
				(p.type === 'integer' && !Number.isInteger(n)) ||
				(p.min !== null && n < p.min) ||
				(p.max !== null && n > p.max)
			if (invalid) {
				setValue(external)
				engine.message('warning', p.label, p.min === 0 ? t('wholeNumber') : t('validNumber'))
				return
			}
			fsmApi.setProperty(p.key, n)
		} else {
			fsmApi.setProperty(p.key, value)
		}
	}

	const onKeyDown = (e: React.KeyboardEvent<HTMLInputElement | HTMLTextAreaElement>) => {
		if (e.key === 'Escape') {
			reverting.current = true
			e.currentTarget.blur()
		}
		if (e.key === 'Enter' && (p.type !== 'multiline' || e.metaKey || e.ctrlKey)) {
			const field = e.currentTarget
			// Enter keeps an invalid condition or output in the field (its error shows below); leaving the field still
			// commits it, so nothing typed is lost
			if (checked) void fsmApi.kotlin.check(checked, value).then((message) => !message && field.blur())
			else field.blur()
		}
	}
	const common = {
		id,
		className: 'input',
		value,
		readOnly,
		onFocus: () => setFocused(true),
		onBlur: () => {
			setFocused(false)
			commit()
		},
		onKeyDown,
	}
	if (p.type === 'multiline') return <textarea {...common} rows={3} onChange={(e) => setValue(e.target.value)} />
	const errorId = `${id}-error`
	return (
		<>
			<input
				{...common}
				className={`input${error ? ' invalid' : ''}`}
				type={numeric ? 'number' : 'text'}
				min={p.min ?? undefined}
				step={p.type === 'integer' ? 1 : 'any'}
				spellCheck={false}
				aria-invalid={!!error}
				aria-describedby={error ? errorId : undefined}
				onChange={(e) => setValue(e.target.value)}
			/>
			{error && (
				<div id={errorId} className="field-error" role="alert">
					{error}
				</div>
			)}
		</>
	)
}

/** The engine's error message for [value] of property [key] (see `WebFsm.check`), or '' if valid or unchecked. */
function useCheck(key: string | null, value: string): string {
	const [error, setError] = useState('')
	useEffect(() => {
		if (!key) return setError('')
		let current = true
		void fsmApi.kotlin.check(key, value).then((message) => current && setError(message))
		return () => {
			current = false
		}
	}, [key, value])
	return error
}
