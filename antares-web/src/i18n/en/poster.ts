import { formatNumber, translator, type Catalog } from '..'

export const en = {
	exported: (fileName: string) => `Exported ${fileName}`,
	title: (project: string) => `Poster of “${project}”`,
	pageSize: 'Page size',
	orientation: 'Orientation',
	borders: 'Borders around circuits',
	circuits: 'Circuits',
	selectedOf: (selected: number, count: number) => `${formatNumber(selected)} of ${formatNumber(count)}`,
	none: 'None',
	all: 'All',
	noCircuits: 'This project has no circuits.',
	preview: 'Poster preview',
	landscape: 'landscape',
	portrait: 'portrait',
	resolution: 'PNG resolution',
	pixels: (width: number, height: number) => `${formatNumber(width)} × ${formatNumber(height)} pixels`,
	downloadPng: 'Download PNG',
	print: 'Print…',
} satisfies Catalog

export const t = translator('poster', en)
