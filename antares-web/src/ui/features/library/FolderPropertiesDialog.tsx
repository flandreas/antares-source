import { useState } from 'react'
import { DialogFrame } from '../../Dialogs'
import type { FolderInfo, Translations } from './api'
import { initialLanguage, type LanguageCode, LanguageSwitch } from './fields'
import { t } from '../../../i18n/en/library'

/** Edits the translated name of a folder, like the desktop's `LibraryFolderPropertiesPanel`. */
export function FolderPropertiesDialog({
	info,
	editable,
	done,
}: {
	info: FolderInfo
	editable: boolean
	done: (name: Translations | null) => void
}) {
	const [name, setName] = useState<Translations>(info.name)
	const [language, setLanguage] = useState<LanguageCode>(() => initialLanguage(info.name))
	const missing = !Object.values(name).some((v) => v.trim())
	const contents = [
		info.circuits > 0 && t('circuits', info.circuits),
		info.items > 0 && (info.circuits > 0 ? t('otherItems', info.items) : t('items', info.items)),
		info.folders > 0 && t('subFolders', info.folders),
	].filter(Boolean)
	return (
		<DialogFrame title={t('folderProperties')} onCancel={() => done(null)}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					if (!missing) done(name)
				}}
			>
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
						{missing && <div className="field-error">{t('enterName')}</div>}
					</div>
					<p className="subtle library-stats">{contents.length > 0 ? t('contains', contents.join(', ')) : t('folderEmpty')}</p>
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={() => done(null)}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary" disabled={!editable || missing}>
						{t('save')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}
