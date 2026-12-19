import { useEffect, useState } from 'react'
import type { DocumentEditorProps } from '../registry'
import { truthTableApi, useExpression, useTable } from './api'
import { RichName } from './RichName'
import { t } from '../../../i18n/en/truthtableEditor'
import { formatNumber } from '../../../i18n'

/** A text field that commits on blur or Enter (Mod+Enter for multiline) and reverts on Escape. */
function CommitField({
	id,
	value: external,
	onCommit,
	readOnly,
	multiline,
}: {
	id: string
	value: string
	onCommit: (value: string) => void
	readOnly: boolean
	multiline?: boolean
}) {
	const [value, setValue] = useState(external)
	const [focused, setFocused] = useState(false)
	useEffect(() => {
		if (!focused) setValue(external)
	}, [external, focused])
	const props = {
		id,
		className: 'input',
		value,
		readOnly,
		onFocus: () => setFocused(true),
		onBlur: () => {
			setFocused(false)
			if (value !== external) onCommit(value)
		},
		onKeyDown: (e: React.KeyboardEvent<HTMLInputElement | HTMLTextAreaElement>) => {
			if (e.key === 'Escape') {
				setValue(external)
				// Blur after the reset has been rendered, so the old value isn't committed
				const target = e.currentTarget
				requestAnimationFrame(() => target.blur())
			}
			if (e.key === 'Enter' && (!multiline || e.metaKey || e.ctrlKey)) e.currentTarget.blur()
		},
	}
	return multiline ? (
		<textarea {...props} rows={4} onChange={(e) => setValue(e.target.value)} />
	) : (
		<input {...props} onChange={(e) => setValue(e.target.value)} />
	)
}

/** Properties of the open truth table (TruthTableBeanInfo: name and description) and its structure. */
export function TruthTableInspector({ state }: DocumentEditorProps) {
	const table = useTable()
	if (!table) return null
	const readOnly = !state.document?.editable
	return (
		<>
			<section className="prop-group">
				<h3>{t('properties')}</h3>
				<div className="prop-row">
					<label className="prop-label" htmlFor="tt-name">
						{t('name')}
					</label>
					<div className="prop-control">
						<CommitField id="tt-name" value={table.name} readOnly={readOnly} onCommit={(v) => v.trim() && truthTableApi.setName(v.trim())} />
					</div>
				</div>
				<div className="prop-row stacked">
					<label className="prop-label" htmlFor="tt-description">
						{t('description')}
					</label>
					<div className="prop-control">
						<CommitField id="tt-description" value={table.description} readOnly={readOnly} multiline onCommit={(v) => truthTableApi.setDescription(v)} />
					</div>
				</div>
			</section>
			<section className="prop-group">
				<h3>{t('structure')}</h3>
				<dl className="tt-facts">
					<dt>{t('inputs')}</dt>
					<dd>
						<NameList names={table.inputs} />
					</dd>
					<dt>{t('outputs')}</dt>
					<dd>
						<NameList names={table.outputs.map((o) => o.label)} />
					</dd>
					<dt>{t('rows')}</dt>
					<dd>{formatNumber(table.rows)}</dd>
					{table.stateColumnCount > 0 && (
						<>
							<dt>{t('stateBits')}</dt>
							<dd>{table.stateColumnCount}</dd>
						</>
					)}
				</dl>
			</section>
			<section className="prop-group tips">
				<h3>{t('tips')}</h3>
				<ul>
					<li>{t('tipDontCare')}</li>
					<li>{t('tipInverted')}</li>
					<li>{t('tipUndo')}</li>
				</ul>
			</section>
		</>
	)
}

/** Properties of the open boolean expressions (BooleanExpressionStorableBeanInfo: name). */
export function ExpressionInspector({ state }: DocumentEditorProps) {
	const expression = useExpression()
	if (!expression) return null
	const readOnly = !state.document?.editable
	return (
		<>
			<section className="prop-group">
				<h3>{t('properties')}</h3>
				<div className="prop-row">
					<label className="prop-label" htmlFor="expr-name">
						{t('name')}
					</label>
					<div className="prop-control">
						<CommitField id="expr-name" value={expression.name} readOnly={readOnly} onCommit={(v) => v.trim() && truthTableApi.setName(v.trim())} />
					</div>
				</div>
				<div className="prop-row inline">
					<label className="prop-label" htmlFor="expr-single">
						{t('singleChar')}
					</label>
					<div className="prop-control">
						<label className="switch">
							<input
								id="expr-single"
								type="checkbox"
								checked={expression.singleChar}
								disabled={readOnly}
								onChange={(e) => truthTableApi.setSingleChar(e.target.checked)}
							/>
							<span className="switch-track" />
						</label>
					</div>
				</div>
			</section>
			<section className="prop-group tips">
				<h3>{t('syntax')}</h3>
				<ul>
					<li>{t('syntaxAssignment')}</li>
					<li>{t('syntaxOperators')}</li>
					<li>{t('syntaxPrecedence')}</li>
					<li>{t('syntaxOmitAnd')}</li>
					<li>{t('syntaxConstants')}</li>
				</ul>
			</section>
		</>
	)
}

const NameList = ({ names }: { names: string[] }) =>
	names.map((name, i) => (
		<span key={i}>
			{i > 0 && ', '}
			<RichName text={name} />
		</span>
	))
