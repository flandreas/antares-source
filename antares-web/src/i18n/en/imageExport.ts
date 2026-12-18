import { formatNumber, translator, type Catalog } from '..'

export const en = {
	title: 'Export image',
	nothingToExport: 'There is nothing to export. Add some components first.',
	light: 'Light',
	dark: 'Dark',
	darkTheme: (name: string) => `${name} (dark)`,
	symbolName: (circuit: string) => `${circuit} symbol`,
	notCreated: 'The image could not be created.',
	exported: (fileName: string) => `Exported ${fileName}`,
	preview: 'Preview of the exported image',
	format: 'Format',
	size: 'Size',
	pixels: (width: number, height: number) => `${formatNumber(width)} × ${formatNumber(height)} px`,
	vector: 'Vector, scales freely',
	colors: 'Colors',
	currentTheme: (theme: string) => `Current theme (${theme})`,
	transparent: 'Transparent background',
	fileName: 'File name',
	tooLarge: 'The image is too large. Choose a smaller size.',
	cancel: 'Cancel',
	export: 'Export',
} satisfies Catalog

export const t = translator('imageExport', en)
