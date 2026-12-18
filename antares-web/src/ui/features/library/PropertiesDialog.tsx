import { useState } from 'react'
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { libraryApi, type LibraryProperties, type PropertiesUpdate, type Translations } from './api'
import { initialLanguage, type LanguageCode, LanguageSwitch } from './fields'
import { t } from '../../../i18n/en/library'

/** Shows the properties of the open project or library (desktop: `ProjectPropertiesAction`, `LibraryPropertiesAction`). */
export async function showProperties(): Promise<void> {
	const update = await dialogs.unique<PropertiesUpdate>('project-properties', async () => {
		const properties = await libraryApi.properties()
		if (!properties) return null
		const editable = engine.state.mode === 'edit'
		return (done) => <PropertiesDialog properties={properties} editable={editable} done={done} />
	})
	if (update) await libraryApi.setProperties(update)
}

type Tab = 'properties' | 'preferences'

/** Like the desktop's `LibraryPropertiesPanel`: translated name and description, and preferences. */
function PropertiesDialog({
	properties,
	editable,
	done,
}: {
	properties: LibraryProperties
	editable: boolean
	done: (update: PropertiesUpdate | null) => void
}) {
	const isProject = properties.kind === 'project'
	const [tab, setTab] = useState<Tab>('properties')
	const [language, setLanguage] = useState<LanguageCode>(() => initialLanguage(properties.name))
	const [name, setName] = useState<Translations>(properties.name)
	const [description, setDescription] = useState<Translations>(properties.description)
	const [preferences, setPreferences] = useState<Record<string, string | number>>(() =>
		Object.fromEntries(properties.preferences.filter((p) => p.value !== null).map((p) => [p.key, p.value as string | number])),
	)

	const nameMissing = !Object.values(name).some((v) => v.trim())
	const rangeError = properties.preferences.find((p) => {
		const v = preferences[p.key]
		return p.type === 'integer' && (typeof v !== 'number' || Number.isNaN(v) || (p.min !== null && v < p.min) || (p.max !== null && v > p.max))
	})
	const invalid = nameMissing || !!rangeError

	const submit = () => {
		if (!invalid) done({ name, description, preferences })
	}

	return (
		<DialogFrame title={isProject ? t('projectPropertiesTitle') : t('libraryPropertiesTitle')} onCancel={() => done(null)}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					submit()
				}}
			>
				<div className="tabs library-tabs" role="tablist">
					{(['properties', 'preferences'] as Tab[]).map((id) => (
						<button
							key={id}
							type="button"
							role="tab"
							aria-selected={tab === id}
							className={tab === id ? 'selected' : ''}
							onClick={() => setTab(id)}
						>
							{id === 'properties' ? t('general') : t('simulation')}
						</button>
					))}
				</div>
				{tab === 'properties' ? (
					<div className="dialog-body library-form">
						<div className="field">
							<div className="field-label-row">
								<span className="field-label">{t('name')}</span>
								<LanguageSwitch value={language} onChange={setLanguage} filled={name} />
							</div>
							<input
								className="input"
								value={name[language] ?? ''}
								readOnly={!editable}
								autoFocus
								aria-label={t('nameIn', language)}
								onChange={(e) => setName({ ...name, [language]: e.target.value })}
							/>
							{nameMissing && <span className="field-error">{t('enterName')}</span>}
						</div>
						<label className="field">
							<span className="field-label">{t('description')}</span>
							<textarea
								className="input"
								rows={4}
								value={description[language] ?? ''}
								readOnly={!editable}
								placeholder={isProject ? t('projectAbout') : t('libraryAbout')}
								onChange={(e) => setDescription({ ...description, [language]: e.target.value })}
							/>
						</label>
						<dl className="library-facts">
							<dt>{t('contents')}</dt>
							<dd>
								{t('circuits', properties.circuits)}, {t('otherItems', properties.items)}, {t('folders', properties.folders)}
							</dd>
							<dt>{t('libraries')}</dt>
							<dd>{properties.imports.length > 0 ? properties.imports.join(', ') : t('none')}</dd>
						</dl>
					</div>
				) : (
					<div className="dialog-body library-form">
						<p className="subtle library-intro">{isProject ? t('projectSettingsIntro') : t('librarySettingsIntro')}</p>
						{properties.preferences.map((p) => (
							<label key={p.key} className="field">
								<span className="field-label">{p.label}</span>
								{p.type === 'choice' ? (
									<select
										className="input select"
										value={String(preferences[p.key] ?? '')}
										disabled={!editable}
										onChange={(e) => setPreferences({ ...preferences, [p.key]: e.target.value })}
									>
										{p.choices?.map((c) => (
											<option key={c.id} value={c.id}>
												{c.label}
											</option>
										))}
									</select>
								) : (
									<input
										className="input"
										type="number"
										min={p.min ?? undefined}
										max={p.max ?? undefined}
										value={Number.isNaN(preferences[p.key]) ? '' : (preferences[p.key] ?? '')}
										readOnly={!editable}
										onChange={(e) => setPreferences({ ...preferences, [p.key]: e.target.valueAsNumber })}
									/>
								)}
								{rangeError?.key === p.key && (
									<span className="field-error">{t('numberRange', String(p.min), String(p.max))}</span>
								)}
							</label>
						))}
					</div>
				)}
				<div className="dialog-actions">
					{!editable && <span className="subtle dialog-actions-note">{t('stopSimulation')}</span>}
					<button type="button" className="btn" onClick={() => done(null)}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary" disabled={!editable || invalid}>
						{t('save')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}
