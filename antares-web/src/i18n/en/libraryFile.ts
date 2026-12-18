import { translator, type Catalog } from '..'

/** Messages of reading `.acl` library files, which is loaded on demand. */
export const en = {
	damaged: "The library file is damaged: its library.xml can't be read.",
	isProject: 'The file is a project. Import it with “Import project file”.',
	notLibrary: 'The file is not an Antares library file.',
	importedLibrary: 'Imported library',
} satisfies Catalog

export const t = translator('libraryFile', en)
