import { useState } from 'react'
import { strToU8, zipSync } from 'fflate'
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { useStoredState } from '../../hooks'
import { download } from '../../projectActions'
import { hdlApi, type HdlErrorLocation, type HdlExportInfo, type HdlFile, type HdlLanguage } from './api'
import { t } from '../../../i18n/en/hdlExport'

/** Shows the export dialog for the open circuit (desktop: `ExportHDLPanel`). */
export async function showHdlExport(language: HdlLanguage) {
	await dialogs.unique<void>(`hdl-export:${language}`, async () => {
		const info = await hdlApi.exportInfo(language)
		if (!info) {
			engine.message('info', t('hdlExport'), t('openDigitalCircuit'))
			return null
		}
		return (done) => <ExportHdlDialog language={language} info={info} onClose={() => done(null)} />
	})
}

/** Downloads a single file directly, or a test bench and its circuit together as zip archive; reports the download. */
function downloadFiles(files: HdlFile[], baseName: string, language: HdlLanguage) {
	if (files.length === 1) {
		download(files[0].name, files[0].content, 'text/plain')
		engine.message('success', '', t('exported', files[0].name))
		return
	}
	const entries = Object.fromEntries(files.map((f) => [f.name, strToU8(f.content)]))
	const zipName = `${baseName}_${language}.zip`
	download(zipName, zipSync(entries, { level: 6 }), 'application/zip')
	const names = files.map((f) => f.name)
	engine.message('success', t('exported', zipName), t('contains', names.slice(0, -1).join(', '), names.at(-1) ?? ''))
}

function ExportHdlDialog({ language, info, onClose }: { language: HdlLanguage; info: HdlExportInfo; onClose: () => void }) {
	const [baseName, setBaseName] = useState(info.baseName)
	// Like the desktop, the first test case is preselected
	const [testcaseId, setTestcaseId] = useState(info.testcases[0]?.id ?? -1)
	const [waitTime, setWaitTime] = useState(String(info.waitTime))
	const [useDelayModel, setUseDelayModel] = useStoredState(`antares.hdl.${language}.useDelayModel`, true)
	const [error, setError] = useState<{ message: string; location: HdlErrorLocation | null } | null>(null)
	const [busy, setBusy] = useState(false)

	const location = error?.location ?? null
	const withTestBench = testcaseId >= 0
	const fileName = `${baseName || '…'}${info.fileExtension}`
	const fileNames = withTestBench ? t('withTestBench', fileName) : fileName

	const submit = async () => {
		if (busy) return
		setBusy(true)
		const result = await hdlApi.export(language, { baseName, testcaseId, waitTime: Number(waitTime), useDelayModel }).finally(() =>
			setBusy(false),
		)
		if (!result) return
		if ('error' in result) {
			setError({ message: result.error, location: result.location ?? null })
			return
		}
		downloadFiles(result.files, baseName, language)
		onClose()
	}

	return (
		<DialogFrame title={`${info.title}`} onCancel={onClose}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					void submit()
				}}
			>
				<div className="dialog-body hdl-form">
					<label className="field">
						<span className="field-label">{info.labels.baseName}</span>
						<div className="hdl-name">
							<input
								className="input"
								value={baseName}
								autoFocus
								spellCheck={false}
								onChange={(e) => {
									setBaseName(e.target.value)
									setError(null)
								}}
							/>
							<span className="hdl-ext">{info.fileExtension}</span>
						</div>
					</label>
					<label className="field">
						<span className="field-label">{info.labels.testcase}</span>
						<select
							className="input select"
							value={testcaseId}
							disabled={info.testcases.length === 0}
							onChange={(e) => {
								setTestcaseId(Number(e.target.value))
								setError(null)
							}}
						>
							<option value={-1}>{t('none')}</option>
							{info.testcases.map((testcase) => (
								<option key={testcase.id} value={testcase.id}>
									{testcase.name}
								</option>
							))}
						</select>
					</label>
					<label className="field">
						<span className="field-label">{info.labels.waitTime}</span>
						<input
							className="input hdl-number"
							type="number"
							min={info.minWaitTime}
							step={1}
							value={waitTime}
							disabled={!withTestBench}
							onChange={(e) => {
								setWaitTime(e.target.value)
								setError(null)
							}}
						/>
					</label>
					<label className="hdl-switch-row">
						<span>{info.labels.delayModel}</span>
						<span className="switch">
							<input type="checkbox" checked={useDelayModel} onChange={(e) => setUseDelayModel(e.target.checked)} />
							<span className="switch-track" />
						</span>
					</label>
					<div className="hdl-files">{t('creates', fileNames)}</div>
					{error && (
						<div className="field-error hdl-error" role="alert">
							{error.message}
							{location && (
								<button
									type="button"
									className="btn btn-sm hdl-show"
									onClick={() => {
										hdlApi.reveal(location)
										onClose()
									}}
								>
									{location.viewId === null ? t('open', location.name) : t('showIn', location.name)}
								</button>
							)}
						</div>
					)}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={onClose}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary" disabled={busy}>
						{t('export')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}
