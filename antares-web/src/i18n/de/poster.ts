import { formatNumber, type Translation } from '..'
import type { en } from '../en/poster'

export default {
	exported: (fileName) => `${fileName} exportiert`,
	title: (project) => `Poster von «${project}»`,
	pageSize: 'Seitengrösse',
	orientation: 'Ausrichtung',
	borders: 'Rahmen um Schaltungen',
	circuits: 'Schaltungen',
	selectedOf: (selected, count) => `${formatNumber(selected)} von ${formatNumber(count)}`,
	none: 'Keine',
	all: 'Alle',
	noCircuits: 'Dieses Projekt hat keine Schaltungen.',
	preview: 'Poster-Vorschau',
	landscape: 'Querformat',
	portrait: 'Hochformat',
	resolution: 'PNG-Auflösung',
	pixels: (width, height) => `${formatNumber(width)} × ${formatNumber(height)} Pixel`,
	downloadPng: 'PNG herunterladen',
	print: 'Drucken…',
} satisfies Translation<typeof en>
