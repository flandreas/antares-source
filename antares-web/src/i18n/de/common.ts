import type { Translation } from '..'
import type { en } from '../en/common'

export default {
	ok: 'OK',
	cancel: 'Abbrechen',
	close: 'Schliessen',
	yes: 'Ja',
	no: 'Nein',
	dismiss: 'Ausblenden',
	enterName: 'Bitte gib einen Namen ein.',
	text: 'Text',
	toFinish: (keys) => `${keys} zum Beenden`,
	thisView: 'Diese Ansicht',
	notShown: (what) => `${what} konnte nicht angezeigt werden.`,
	tryAgain: 'Nochmals versuchen',
	closeView: 'Ansicht schliessen',
	circuitName: (n) => (n === 1 ? 'Schaltung' : `Schaltung ${n}`),
} satisfies Translation<typeof en>
