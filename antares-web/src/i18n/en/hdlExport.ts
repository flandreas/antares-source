import { translator, type Catalog } from '..'

export const en = {
	hdlExport: 'HDL export',
	openDigitalCircuit: 'Open a digital circuit to export it.',
	exported: (file: string) => `Exported ${file}`,
	contains: (names: string, last: string) => `Contains ${names} and ${last}`,
	withTestBench: (files: string) => `${files} + test bench`,
	none: 'None',
	creates: (files: string) => `Creates ${files}`,
	open: (name: string) => `Open ${name}`,
	showIn: (name: string) => `Show in ${name}`,
	cancel: 'Cancel',
	export: 'Export',
} satisfies Catalog

export const t = translator('hdlExport', en)
