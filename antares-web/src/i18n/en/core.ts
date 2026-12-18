import { translator, type Catalog } from '..'

/** Errors of the editor engine shown on the start and failure screens. */
export const en = {
	browserTooOld: 'This browser is too old for Antares. Please update it, or use a current Chrome, Edge, Firefox or Safari.',
	movedToOtherTab: 'The editor moved to another tab',
	engineStopped: 'The editor engine stopped unexpectedly',
	engineUnreadable: 'The editor engine sent an unreadable message',
	engineCouldNotStart: 'The engine could not be started',
	engineUnreadableStart: 'The engine sent an unreadable message',
	stateUnreadable: 'The editor state could not be read',
	queryFailed: (what: string, error: string) => `The editor could not read its ${what}: ${error}`,
	circuits: (n: number) => (n === 1 ? '1 circuit' : `${n} circuits`),
	closeOtherTabs: 'Antares is open in other tabs too. Close them, then reload to get the new version.',
} satisfies Catalog

export const t = translator('core', en)
