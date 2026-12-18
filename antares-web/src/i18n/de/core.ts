import type { Translation } from '..'
import type { en } from '../en/core'

export default {
	browserTooOld:
		'Dieser Browser ist zu alt für Antares. Bitte aktualisiere ihn oder verwende einen aktuellen Chrome, Edge, Firefox oder Safari.',
	movedToOtherTab: 'Der Editor wurde in einen anderen Tab verschoben',
	engineStopped: 'Die Editor-Engine wurde unerwartet beendet',
	engineUnreadable: 'Die Editor-Engine hat eine unlesbare Nachricht gesendet',
	engineCouldNotStart: 'Die Engine konnte nicht gestartet werden',
	engineUnreadableStart: 'Die Engine hat eine unlesbare Nachricht gesendet',
	stateUnreadable: 'Der Zustand des Editors konnte nicht gelesen werden',
	queryFailed: (what, error) => `Der Editor konnte «${what}» nicht lesen: ${error}`,
	circuits: (n) => (n === 1 ? '1 Schaltung' : `${n} Schaltungen`),
} satisfies Translation<typeof en>
