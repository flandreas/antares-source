// Converts between exported library JSON (Kotlin `WebLibraries.exportLibrary`) and the desktop's `.acl` library
// files, which like `.acp` project files are zip archives of the library directory: `<uuid>/library.xml`,
// `<uuid>/<circuit>.cir` and images. The editor keeps images as `data:` URLs.
import { strToU8 } from 'fflate'
import { zipAsync } from '../../../core/zip'
import { dataUrlToBytes, imageMimeType } from '../../../core/dataUrl'
import { ImportError, libraryFiles, libraryName, unzipBounded, xmlRoot } from '../../../core/projectFile'

interface ExportedLibrary {
	format: string
	uuid: string
	name: string
	files: Record<string, string>
}

export const LIBRARY_EXPORT_FORMAT = 'antares-library'

export function libraryToAcl(json: string): Promise<Uint8Array> {
	const library = JSON.parse(json) as ExportedLibrary
	const entries: Record<string, Uint8Array> = {}
	for (const [name, content] of Object.entries(library.files)) {
		const image = imageMimeType(name) && content.startsWith('data:')
		entries[`${library.uuid}/${name}`] = image ? dataUrlToBytes(content) : strToU8(content)
	}
	return zipAsync(entries)
}

/** Reads a `.acl` file and returns the library in the editor's import JSON format plus its name. */
export async function aclToLibrary(data: Uint8Array): Promise<{ json: string; name: string }> {
	const files = libraryFiles(await unzipBounded(data, 'library'), 'library')
	const root = xmlRoot(files['library.xml'])
	if (!root) throw new ImportError("The library file is damaged: its library.xml can't be read.")
	if (root.tagName === 'project') throw new ImportError('The file is a project. Import it with “Import project file”.')
	if (root.tagName !== 'library') throw new ImportError('The file is not an Antares library file.')
	const uuid = root.getAttribute('uuid') ?? ''
	const name = libraryName(root) ?? 'Imported library'
	return { json: JSON.stringify({ format: LIBRARY_EXPORT_FORMAT, version: 1, uuid, name, files }), name }
}
