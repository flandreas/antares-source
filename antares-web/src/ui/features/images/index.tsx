// Images of a project (desktop: ImportImageAction, ImageGraphDesktopItemSwing). Images are imported from the
// project panel, placed into circuits by dragging their project item onto the canvas, and used by image switches.
import { useEffect, useState } from 'react'
import { Download, ImagePlus, Pencil, Replace } from 'lucide-react'
import { engine } from '../../../core/engine'
import { dataUrlMimeType, dataUrlToBytes, IMAGE_TYPES, imageMimeType, svgSize, type Size } from '../../../core/dataUrl'
import { askNewItemName, download, renameItem } from '../../projectActions'
import { useQuery } from '../../hooks'
import { documentEditors, documentInspectors, newItemActions, register } from '../registry'
import { formatNumber, locale } from '../../../i18n'
import { t } from '../../../i18n/en/images'
import './images.css'

interface ImageInfo {
	uuid: string
	name: string
	/** File extension: png, jpg, gif or svg */
	type: string
	/** The image as `data:` URL */
	url: string
}

/** Images are stored in the browser; very large files would slow down saving and exporting. */
const MAX_SIZE = 8 * 1024 * 1024

const ACCEPT = [...new Set(Object.values(IMAGE_TYPES)), ...Object.keys(IMAGE_TYPES).map((e) => `.${e}`)].join(',')

/** Lets the user pick an image file and returns it as `data:` URL, or null if cancelled or invalid. */
function pickImage(): Promise<{ name: string; url: string } | null> {
	return new Promise((resolve) => {
		const input = document.createElement('input')
		input.type = 'file'
		input.accept = ACCEPT
		input.onchange = () => {
			const file = input.files?.[0]
			if (!file) return resolve(null)
			const mime = imageMimeType(file.name) ?? (Object.values(IMAGE_TYPES).includes(file.type) ? file.type : undefined)
			if (!mime) {
				engine.message('error', t('unsupported'), t('chooseFormat'))
				return resolve(null)
			}
			if (file.size > MAX_SIZE) {
				engine.message('error', t('tooLarge'), t('maxSize', MAX_SIZE / 1024 / 1024))
				return resolve(null)
			}
			const reader = new FileReader()
			reader.onload = () => {
				// Normalize the MIME type (e.g. some systems report SVGs as text/xml)
				const url = String(reader.result).replace(/^data:[^;,]*/, `data:${mime}`)
				resolve({ name: file.name.replace(/\.[^.]+$/, ''), url })
			}
			reader.onerror = () => resolve(null)
			reader.readAsDataURL(file)
		}
		input.click()
	})
}

async function importImage() {
	const picked = await pickImage()
	if (!picked) return
	const name = await askNewItemName(t('importTitle'), 'image', picked.name || t('defaultName'), t('import'))
	if (!name) return
	const uuid = await engine.api.images.importImage(name, picked.url)
	if (uuid) engine.message('success', '', t('imported', name))
}

async function replaceImage(uuid: string) {
	const picked = await pickImage()
	if (!picked) return
	await engine.api.images.replaceImage(uuid, picked.url)
}

async function downloadImage(info: ImageInfo) {
	const safe = info.name.replace(/[^\w\- ]+/g, '').trim() || 'image'
	const fileName = `${safe}.${info.type}`
	download(fileName, dataUrlToBytes(info.url), dataUrlMimeType(info.url))
	engine.message('success', '', t('exported', fileName))
}

/** The open image; null until it is loaded. */
function useImage(): ImageInfo | null {
	const uuid = engine.state.document?.kind === 'image' ? engine.state.document.uuid : ''
	return useQuery<ImageInfo | null>('images.describe', uuid) ?? null
}

/** The pixel size of an image as used in circuits, once known. */
function useImageSize(url: string | undefined): Size | null {
	const [size, setSize] = useState<Size | null>(null)
	useEffect(() => {
		setSize(null)
		if (!url) return
		if (dataUrlMimeType(url) === 'image/svg+xml') return setSize(svgSize(url))
		const img = new Image()
		img.onload = () => setSize({ width: img.naturalWidth, height: img.naturalHeight })
		img.src = url
	}, [url])
	return size
}

/** The decoded size of a `data:` URL, without decoding it. */
function byteSize(url: string): number {
	const payload = url.slice(url.indexOf(',') + 1)
	if (!url.slice(0, url.indexOf(',')).endsWith(';base64')) return new TextEncoder().encode(decodeURIComponent(payload)).length
	return Math.floor((payload.length * 3) / 4) - (payload.endsWith('==') ? 2 : payload.endsWith('=') ? 1 : 0)
}

/** [bytes] in kilobytes, with one decimal below 10 KB (e.g. 2.5, or 2,5 in German). */
const kilobytes = (bytes: number) => {
	const digits = bytes < 10240 ? 1 : 0
	return new Intl.NumberFormat(locale, { minimumFractionDigits: digits, maximumFractionDigits: digits }).format(bytes / 1024)
}

const typeLabel = (type: string) => (type === 'jpg' ? 'JPEG' : type.toUpperCase())

/** The open image, shown in the main area. */
function ImageDocument() {
	const info = useImage()
	const size = useImageSize(info?.url)
	const editable = engine.state.document?.editable ?? false
	if (!info) return null
	return (
		<div className="image-doc">
			<div className="image-toolbar">
				<span className="image-title truncate">{info.name}</span>
				<span className="image-spacer" />
				<button type="button" className="btn btn-sm" disabled={!editable} onClick={() => void replaceImage(info.uuid)}>
					<Replace size={14} /> {t('replace')}
				</button>
				<button type="button" className="btn btn-sm" onClick={() => void downloadImage(info)}>
					<Download size={14} /> {t('download')}
				</button>
			</div>
			<div className="image-stage">
				{size && <img className="image-preview" src={info.url} alt={info.name} width={size.width} height={size.height} draggable={false} />}
			</div>
		</div>
	)
}

/** Name, type and size of the open image (desktop: ImageIdentification properties). */
function ImageInspector() {
	const info = useImage()
	const size = useImageSize(info?.url)
	const editable = engine.state.document?.editable ?? false
	if (!info) return null
	const bytes = byteSize(info.url)
	return (
		<>
			<section className="prop-group">
				<h3>{t('image')}</h3>
				<div className="prop-row">
					<span className="prop-label">{t('name')}</span>
					<div className="prop-control image-name-row">
						<span className="prop-static truncate">{info.name}</span>
						<button
							type="button"
							className="icon-btn small"
							title={t('rename')}
							disabled={!editable}
							onClick={() => void renameItem({ uuid: info.uuid, name: info.name, kind: 'image' })}
						>
							<Pencil size={13} />
						</button>
					</div>
				</div>
				<div className="prop-row">
					<span className="prop-label">{t('format')}</span>
					<span className="prop-static">{typeLabel(info.type)}</span>
				</div>
				<div className="prop-row">
					<span className="prop-label">{t('size')}</span>
					<span className="prop-static">{size ? `${formatNumber(Math.round(size.width))} × ${formatNumber(Math.round(size.height))} px` : '–'}</span>
				</div>
				<div className="prop-row">
					<span className="prop-label">{t('fileSize')}</span>
					<span className="prop-static">{bytes < 1024 ? t('bytes', bytes) : t('kilobytes', kilobytes(bytes))}</span>
				</div>
			</section>
			<section className="prop-group">
				<div className="hint subtle">{t('usage')}</div>
			</section>
		</>
	)
}

// The label is a getter and the action is keyed without it: messages can't be looked up while modules load
register(newItemActions, (a) => a.id, {
	id: 'image',
	get label() {
		return t('importMenu')
	},
	icon: <ImagePlus size={15} />,
	run: importImage,
})
documentEditors.image = ImageDocument
documentInspectors.image = ImageInspector
