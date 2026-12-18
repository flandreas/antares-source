import { formatNumber, translator, type Catalog } from '..'

type Kind = 'project' | 'library'

/** Why a project or library file can't be imported (core/projectFile.ts, loaded on demand). */
export const en = {
	tooLarge: (kind: Kind, mb: number) => `The ${kind} file is too large (more than ${formatNumber(mb)} MB).`,
	tooLargeUnpacked: (kind: Kind, mb: number, files: number) =>
		`The ${kind} file is too large when unpacked (more than ${formatNumber(mb)} MB or ${formatNumber(files)} files).`,
	notAntaresFile: (kind: Kind) => `The file is not an Antares ${kind} file, or it is damaged.`,
	noLibraryXml: (kind: Kind) => `The file is not an Antares ${kind} file: it has no library.xml.`,
	several: (kind: Kind, n: number) => `The file contains ${formatNumber(n)} ${kind === 'library' ? 'libraries' : 'projects'}; import them one by one.`,
	damaged: "The project file is damaged: its library.xml can't be read.",
	isLibrary: 'The file is a library. Import it under “Your libraries”.',
	notProject: 'The file is not an Antares project file.',
	importedProject: 'Imported project',
} satisfies Catalog

export const t = translator('projectFile', en)
