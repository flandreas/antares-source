import type { Translation } from '..'
import type { en } from '../en/hdlExport'

export default {
	hdlExport: 'HDL-Export',
	openDigitalCircuit: 'Öffne eine digitale Schaltung, um sie zu exportieren.',
	exported: (file) => `${file} exportiert`,
	contains: (names, last) => `Enthält ${names} und ${last}`,
	withTestBench: (files) => `${files} + Test Bench`,
	none: 'Keiner',
	creates: (files) => `Erzeugt ${files}`,
	open: (name) => `${name} öffnen`,
	showIn: (name) => `In ${name} zeigen`,
	cancel: 'Abbrechen',
	export: 'Exportieren',
} satisfies Translation<typeof en>
