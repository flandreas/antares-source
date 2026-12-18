import { useEffect, useState } from 'react'
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { useStoredState } from '../../hooks'
import { download } from '../../projectActions'
import { exportApi, type ThemeInfo } from './api'
import { t } from '../../../i18n/en/imageExport'

type ImageFormat = 'png' | 'jpeg' | 'svg'

const formats: Array<{ id: ImageFormat; label: string; mime: string }> = [
	{ id: 'png', label: 'PNG', mime: 'image/png' },
	{ id: 'jpeg', label: 'JPEG', mime: 'image/jpeg' },
	{ id: 'svg', label: 'SVG', mime: 'image/svg+xml' },
]

const scales = [0.5, 1, 2, 3, 4]

/** Browsers fail to create larger canvases. */
const MAX_PIXELS = 16384

/** A file name for [name] without characters that file systems don't accept. */
export const safeFileName = (name: string, fallback: string) => name.replace(/[\\/:*?"<>|]+/g, '').trim() || fallback

/**
 * Exports the shown circuit or symbol as image (desktop: `ExportSvgAction`, `ExportRasterImageAction`),
 * asking for format, size, theme and background.
 */
export async function showImageExport() {
	await dialogs.unique<null>('image-export', async () => {
		const size = engine.state.circuit ? await exportApi.drawingSize() : null
		if (!size) {
			engine.message('info', t('title'), t('nothingToExport'))
			return null
		}
		const themes = await exportApi.themes()
		return (done) => <ImageExportDialog size={size} themes={themes} onClose={() => done(null)} />
	})
}

/** The app's names for the engine's light and dark themes; other themes keep their name. */
const themeLabel = (theme: ThemeInfo) =>
	theme.id === 'Winter' ? t('light') : theme.id === 'Darcula' ? t('dark') : theme.dark ? t('darkTheme', theme.id) : theme.id

function ImageExportDialog({
	size,
	themes,
	onClose,
}: {
	size: { width: number; height: number }
	themes: ThemeInfo[]
	onClose: () => void
}) {
	const [format, setFormat] = useStoredState<ImageFormat>('antares.export.format', 'png')
	const [scale, setScale] = useStoredState('antares.export.scale', 2)
	const [storedTheme, setTheme] = useStoredState('antares.export.theme', '')
	const [transparentSetting, setTransparent] = useStoredState('antares.export.transparent', false)
	const circuitName = engine.state.view === 'symbol' ? t('symbolName', engine.state.circuit?.name ?? '') : (engine.state.circuit?.name ?? 'circuit')
	const [name, setName] = useState(safeFileName(circuitName, 'circuit'))
	const [error, setError] = useState<string | null>(null)

	// A stored theme may no longer exist; '' means the editor's current theme
	const theme = themes.some((t) => t.id === storedTheme) ? storedTheme : ''
	const transparent = transparentSetting && format !== 'jpeg'
	const raster = format !== 'svg'
	const width = Math.round(size.width * scale)
	const height = Math.round(size.height * scale)
	const tooLarge = raster && (width > MAX_PIXELS || height > MAX_PIXELS)
	const extension = format === 'jpeg' ? 'jpg' : format

	// The preview is the SVG export, which looks like the raster images; the previous one stays while the next loads
	const [preview, setPreview] = useState('')
	useEffect(() => {
		let current = true
		void exportApi.svg(theme, transparent).then((svg) => {
			if (current) setPreview(svg ? `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}` : '')
		})
		return () => {
			current = false
		}
	}, [theme, transparent])

	const submit = async () => {
		const fileName = `${safeFileName(name, 'circuit')}.${extension}`
		if (format === 'svg') {
			const svg = await exportApi.svg(theme, transparent)
			if (!svg) return
			download(fileName, svg, 'image/svg+xml')
		} else {
			if (tooLarge) return
			const mime = formats.find((f) => f.id === format)!.mime
			const url = await exportApi.rasterImage(width, height, scale, theme, transparent, mime)
			if (!url) {
				setError(t('notCreated'))
				return
			}
			download(fileName, await (await fetch(url)).blob(), mime)
		}
		engine.message('success', '', t('exported', fileName))
		onClose()
	}

	return (
		<DialogFrame title={t('title')} onCancel={onClose}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					void submit()
				}}
			>
				<div className="dialog-body export-form">
					<div className={`export-preview${transparent ? ' transparent' : ''}`}>
						{preview && <img src={preview} alt={t('preview')} />}
					</div>
					<div className="export-row">
						<span className="field-label">{t('format')}</span>
						<div className="segmented small" role="radiogroup" aria-label={t('format')}>
							{formats.map((f) => (
								<button
									key={f.id}
									type="button"
									role="radio"
									aria-checked={format === f.id}
									className={format === f.id ? 'selected' : ''}
									onClick={() => setFormat(f.id)}
								>
									{f.label}
								</button>
							))}
						</div>
					</div>
					<label className="export-row">
						<span className="field-label">{t('size')}</span>
						<span className="export-size">
							<select className="input select" value={scale} disabled={!raster} onChange={(e) => setScale(Number(e.target.value))}>
								{scales.map((s) => (
									<option key={s} value={s}>
										{s * 100}%
									</option>
								))}
							</select>
							<span className={`export-dims${tooLarge ? ' error' : ''}`}>
								{raster ? t('pixels', width, height) : t('vector')}
							</span>
						</span>
					</label>
					<label className="export-row">
						<span className="field-label">{t('colors')}</span>
						<select className="input select" value={theme} onChange={(e) => setTheme(e.target.value)}>
							<option value="">{t('currentTheme', themes[0] ? themeLabel(themes[0]) : '')}</option>
							{themes.slice(1).map((theme) => (
								<option key={theme.id} value={theme.id}>
									{themeLabel(theme)}
								</option>
							))}
						</select>
					</label>
					<label className={`export-row export-switch${format === 'jpeg' ? ' disabled' : ''}`}>
						<span className="field-label">{t('transparent')}</span>
						<span className="switch">
							<input
								type="checkbox"
								checked={transparent}
								disabled={format === 'jpeg'}
								onChange={(e) => setTransparent(e.target.checked)}
							/>
							<span className="switch-track" />
						</span>
					</label>
					<label className="export-row">
						<span className="field-label">{t('fileName')}</span>
						<span className="export-name">
							<input
								className="input"
								value={name}
								spellCheck={false}
								onChange={(e) => {
									setName(e.target.value)
									setError(null)
								}}
							/>
							<span className="export-ext">.{extension}</span>
						</span>
					</label>
					{tooLarge && <div className="field-error">{t('tooLarge')}</div>}
					{error && <div className="field-error">{error}</div>}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={onClose}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary" autoFocus disabled={tooLarge}>
						{t('export')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}
