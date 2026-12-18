// Converts between exported project JSON (from the Kotlin editor) and the desktop's `.acp` project files,
// which are zip archives of the project directory: `<uuid>/library.xml`, `<uuid>/<circuit>.cir` and
// images as `<uuid>/<image>.<png|jpg|gif|svg>`. The editor keeps images as `data:` URLs.
import { strFromU8, strToU8 } from 'fflate'
import { unzipAsync, zipAsync } from './zip'
import { bytesToDataUrl, dataUrlToBytes, imageMimeType } from './dataUrl'

interface ExportedProject {
	format: string
	version: number
	uuid: string
	name: string
	files: Record<string, string>
}

export function projectToAcp(json: string): Promise<Uint8Array> {
	const project = JSON.parse(json) as ExportedProject
	const entries: Record<string, Uint8Array> = {}
	for (const [name, content] of Object.entries(project.files)) {
		const image = imageMimeType(name) && content.startsWith('data:')
		entries[`${project.uuid}/${name}`] = image ? dataUrlToBytes(content) : strToU8(content)
	}
	return zipAsync(entries)
}

/**
 * Limits for unpacking `.acp` and `.acl` files, so that a malicious archive (a "zip bomb") can't exhaust memory.
 * fflate allocates each file's output with its declared size and doesn't grow it, so checking the declared sizes is
 * enough. The largest sample project is about 1 MB unpacked.
 */
const MAX_ARCHIVE_SIZE = 50 * 1024 * 1024
const MAX_UNPACKED_SIZE = 200 * 1024 * 1024
const MAX_FILES = 10_000

/** An error whose message explains to the user why a file can't be imported. */
export class ImportError extends Error {}

/** Unpacks the [kind] file [data] (e.g. "project"), failing if it exceeds the limits above or isn't a zip archive. */
export async function unzipBounded(data: Uint8Array, kind: string): Promise<Record<string, Uint8Array>> {
	if (data.length > MAX_ARCHIVE_SIZE) throw new ImportError(`The ${kind} file is too large (more than ${MAX_ARCHIVE_SIZE >> 20} MB).`)
	let files = 0
	let size = 0
	let tooLarge = false
	try {
		return await unzipAsync(data, {
			filter: (file) => {
				size += file.originalSize
				if (++files > MAX_FILES || size > MAX_UNPACKED_SIZE) {
					tooLarge = true
					throw new Error('Too large')
				}
				return true
			},
		})
	} catch {
		throw new ImportError(
			tooLarge
				? `The ${kind} file is too large when unpacked (more than ${MAX_UNPACKED_SIZE >> 20} MB or ${MAX_FILES} files).`
				: `The file is not an Antares ${kind} file, or it is damaged.`,
		)
	}
}

/**
 * Finds the one directory in [entries] with a `library.xml` (desktop files have `<uuid>/library.xml`) and returns its
 * files, images as `data:` URLs.
 */
export function libraryFiles(entries: Record<string, Uint8Array>, kind: string): Record<string, string> {
	const libraries = Object.keys(entries).filter((p) => p === 'library.xml' || /^[^/]+\/library\.xml$/.test(p))
	if (libraries.length === 0) throw new ImportError(`The file is not an Antares ${kind} file: it has no library.xml.`)
	if (libraries.length > 1) throw new ImportError(`The file contains ${libraries.length} ${kind}s; import them one by one.`)
	const dir = libraries[0].slice(0, libraries[0].length - 'library.xml'.length)
	const files: Record<string, string> = {}
	for (const [path, bytes] of Object.entries(entries)) {
		if (path.startsWith(dir) && !path.endsWith('/') && !path.slice(dir.length).includes('/')) {
			const name = path.slice(dir.length)
			const mime = imageMimeType(name)
			files[name] = mime ? bytesToDataUrl(bytes, mime) : strFromU8(bytes)
		}
	}
	return files
}

/** The root element of [xml], or null if it isn't well-formed XML. */
export function xmlRoot(xml: string): Element | null {
	const doc = new DOMParser().parseFromString(xml, 'text/xml')
	return doc.querySelector('parsererror') ? null : doc.documentElement
}

/** The English (or first) name of the library or project with the root element [root]. */
export function libraryName(root: Element): string | null {
	return (
		root.querySelector(":scope > folder > libraryFolder > name > translation[lang='en']")?.getAttribute('text') ??
		root.querySelector(':scope > folder > libraryFolder > name > translation')?.getAttribute('text') ??
		null
	)
}

/** Reads a `.acp` file and returns the project in the editor's import JSON format plus its name. */
export async function acpToProject(data: Uint8Array): Promise<{ json: string; name: string; uuid: string }> {
	const files = libraryFiles(await unzipBounded(data, 'project'), 'project')
	const root = xmlRoot(files['library.xml'])
	if (!root) throw new ImportError("The project file is damaged: its library.xml can't be read.")
	if (root.tagName === 'library') throw new ImportError('The file is a library. Import it under “Your libraries”.')
	const uuid = root.getAttribute('uuid') ?? ''
	if (!uuid || root.tagName !== 'project') throw new ImportError('The file is not an Antares project file.')
	const name = libraryName(root) ?? 'Imported project'
	return { json: JSON.stringify({ format: 'antares-project', version: 1, uuid, name, files }), name, uuid }
}
