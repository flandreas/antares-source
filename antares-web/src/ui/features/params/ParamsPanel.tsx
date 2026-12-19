import { useState } from 'react'
import { Plus, SlidersHorizontal, Trash2 } from 'lucide-react'
import { EmptyState } from '../../EmptyState'
import { dialogs } from '../../Dialogs'
import type { DocumentEditorProps } from '../registry'
import { paramsApi, useParamDefinitions, type ParamDefinition, type ParamDefinitions, type ParamDraft } from './api'
import { t } from '../../../i18n/en/paramsPanel'

/**
 * Parameter definitions of the open circuit (desktop: "Parameter Definitions" dialog of the circuit's
 * "Parameters" property). Each saved change is undoable.
 */
export function ParamsPanel(_: DocumentEditorProps) {
	const defs = useParamDefinitions()
	const [selectedName, setSelectedName] = useState<string | null>(null)
	const [adding, setAdding] = useState(false)

	if (defs === undefined) return <div className="panel-scroll inspector-body" />
	if (!defs) return <div className="inspector-empty">{t('noCircuit')}</div>

	const selected = adding ? null : (defs.items.find((d) => d.name === selectedName) ?? null)
	const editable = defs.editable

	const remove = async (d: ParamDefinition) => {
		const ok = await dialogs.confirm({
			title: t('removeTitle'),
			message: t('removeMessage', d.name),
			confirmLabel: t('remove'),
			danger: true,
		})
		if (!ok) return
		paramsApi.remove(d.name)
		setSelectedName(null)
	}

	return (
		<div className="panel-scroll inspector-body">
			{/* Like the Tests and Scenarios tabs: actions first, then the list */}
			<div className="feature-toolbar">
				<button
					type="button"
					className="btn btn-sm"
					disabled={!editable}
					onClick={() => {
						setAdding(true)
						setSelectedName(null)
					}}
				>
					<Plus size={14} /> {t('newParameter')}
				</button>
			</div>
			<section className="prop-group">
				<h3>{t('definitions')}</h3>
				{!editable && <div className="hint params-hint">{readOnlyReason()}</div>}
				{defs.items.length === 0 && !adding ? (
					<EmptyState icon={<SlidersHorizontal size={18} />} title={t('emptyTitle')}>
						{t('emptyBefore')}
						<code>n</code>
						{t('emptyMiddle')}
						<code>=n</code>
						{t('emptyAfter')}
					</EmptyState>
				) : (
					<ul className="params-list" role="listbox" aria-label={t('parameters')}>
						{defs.items.map((d) => (
							<li key={d.name}>
								<button
									type="button"
									role="option"
									aria-selected={selected?.name === d.name}
									className={`params-item${selected?.name === d.name ? ' selected' : ''}`}
									onClick={() => {
										setAdding(false)
										setSelectedName(selected?.name === d.name ? null : d.name)
									}}
								>
									<span className="params-name">{d.name}</span>
									<span className="params-meta">
										{d.typeLabel} · {d.valueLabel || '""'}
										{d.semantic && ` · ${d.semanticLabel}`}
									</span>
								</button>
							</li>
						))}
						{adding && (
							<li>
								<div className="params-item selected params-new">{t('newParameter')}</div>
							</li>
						)}
					</ul>
				)}
			</section>
			{(adding || selected) && (
				<section className="prop-group">
					<h3>{adding ? t('newParameter') : t('parameter', selected!.name)}</h3>
					<ParamForm
						// Reset the draft when the definition changes, e.g. by undo
						key={adding ? '+' : JSON.stringify(selected)}
						defs={defs}
						definition={selected}
						editable={editable}
						onSaved={(name) => {
							setAdding(false)
							setSelectedName(name)
						}}
						onCancel={() => {
							setAdding(false)
							setSelectedName(null)
						}}
						onRemove={selected ? () => void remove(selected) : undefined}
					/>
				</section>
			)}
		</div>
	)
}

function readOnlyReason() {
	return t('readOnly')
}

function uniqueName(defs: ParamDefinitions) {
	for (const base of ['n', 'm', 'k']) {
		if (!defs.items.some((d) => d.name === base)) return base
	}
	let i = 1
	while (defs.items.some((d) => d.name === `p${i}`)) i++
	return `p${i}`
}

function ParamForm({
	defs,
	definition,
	editable,
	onSaved,
	onCancel,
	onRemove,
}: {
	defs: ParamDefinitions
	definition: ParamDefinition | null
	editable: boolean
	onSaved: (name: string) => void
	onCancel: () => void
	onRemove?: () => void
}) {
	const firstType = defs.types[0]
	const [draft, setDraft] = useState<ParamDraft>(() =>
		definition
			? {
					name: definition.name,
					type: definition.type,
					value: definition.value,
					semantic: definition.semantic ?? '',
					description: definition.description,
				}
			: { name: uniqueName(defs), type: firstType?.id ?? '', value: firstType?.initial ?? '', semantic: '', description: '' },
	)
	const [error, setError] = useState<string | null>(null)
	const [busy, setBusy] = useState(false)
	const type = defs.types.find((x) => x.id === draft.type)
	const dirty =
		!definition ||
		draft.name !== definition.name ||
		draft.type !== definition.type ||
		draft.value !== definition.value ||
		draft.semantic !== (definition.semantic ?? '') ||
		draft.description !== definition.description

	const update = (patch: Partial<ParamDraft>) => {
		setDraft((d) => ({ ...d, ...patch }))
		setError(null)
	}

	const save = async () => {
		setBusy(true)
		const err = await paramsApi.save(definition?.name ?? '', draft).finally(() => setBusy(false))
		if (err) setError(err)
		else onSaved(draft.name.trim())
	}

	return (
		<form
			className="params-form"
			onSubmit={(e) => {
				e.preventDefault()
				if (editable && dirty && !busy) void save()
			}}
		>
			<Row label={t('name')}>
				<input
					className="input params-mono"
					value={draft.name}
					disabled={!editable}
					spellCheck={false}
					autoFocus={!definition}
					onChange={(e) => update({ name: e.target.value })}
				/>
			</Row>
			<Row label={t('type')}>
				<select
					className="input select"
					value={draft.type}
					disabled={!editable}
					onChange={(e) => {
						const chosen = defs.types.find((x) => x.id === e.target.value)
						update({ type: e.target.value, value: chosen?.initial ?? '' })
					}}
				>
					{defs.types.map((x) => (
						<option key={x.id} value={x.id}>
							{x.label}
						</option>
					))}
				</select>
			</Row>
			<Row label={t('defaultValue')}>
				{type?.choices ? (
					<div className="select-wrap">
						{type.choices.some((c) => c.color) && (
							<span className="color-dot" style={{ background: type.choices.find((c) => c.id === draft.value)?.color ?? 'transparent' }} />
						)}
						<select className="input select" value={draft.value} disabled={!editable} onChange={(e) => update({ value: e.target.value })}>
							{type.choices.map((c) => (
								<option key={c.id} value={c.id}>
									{c.label}
								</option>
							))}
						</select>
					</div>
				) : (
					<input
						className="input"
						value={draft.value}
						disabled={!editable}
						inputMode={draft.type === 'Long' ? 'numeric' : undefined}
						onChange={(e) => update({ value: e.target.value })}
					/>
				)}
			</Row>
			<Row label={t('semantic')}>
				<select className="input select" value={draft.semantic} disabled={!editable} onChange={(e) => update({ semantic: e.target.value })}>
					<option value="">{t('none')}</option>
					{defs.semantics.map((s) => (
						<option key={s.id} value={s.id}>
							{s.label}
						</option>
					))}
				</select>
			</Row>
			<div className="prop-row stacked">
				<label className="prop-label" htmlFor="params-desc">
					{t('description')}
				</label>
				<textarea
					id="params-desc"
					className="input params-desc"
					rows={3}
					value={draft.description}
					disabled={!editable}
					onChange={(e) => update({ description: e.target.value })}
				/>
			</div>
			{error && <div className="field-error">{error}</div>}
			{editable && (
				<div className="params-actions">
					{onRemove && (
						<button type="button" className="icon-btn params-remove" onClick={onRemove} title={t('removeTitle')} aria-label={t('removeTitle')}>
							<Trash2 size={15} />
						</button>
					)}
					<span className="params-spacer" />
					<button type="button" className="btn btn-sm" onClick={onCancel}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-sm btn-primary" disabled={!dirty}>
						{definition ? t('apply') : t('add')}
					</button>
				</div>
			)}
		</form>
	)
}

function Row({ label, children }: { label: string; children: React.ReactNode }) {
	return (
		<label className="prop-row">
			<span className="prop-label">{label}</span>
			<span className="prop-control">{children}</span>
		</label>
	)
}
