import { formatNumber, translator, type Catalog } from '..'

export const en = {
	unsupported: 'Unsupported image',
	chooseFormat: 'Choose a PNG, JPEG, GIF or SVG file.',
	tooLarge: 'Image too large',
	maxSize: (mb: number) => `Images can have at most ${mb} MB.`,
	importTitle: 'Import image',
	defaultName: 'Image',
	import: 'Import',
	imported: (name: string) => `Imported “${name}”. Drag it from the project panel onto a circuit to show it there.`,
	exported: (fileName: string) => `Exported ${fileName}`,
	replace: 'Replace…',
	download: 'Download',
	image: 'Image',
	name: 'Name',
	rename: 'Rename',
	format: 'Format',
	size: 'Size',
	fileSize: 'File size',
	bytes: (n: number) => `${formatNumber(n)} bytes`,
	kilobytes: (kb: string) => `${kb} KB`,
	usage:
		'To show this image in a circuit, drag it from the project panel onto the circuit. Image switches can use it as their on or off picture.',
	importMenu: 'Import image…',
} satisfies Catalog

export const t = translator('images', en)
