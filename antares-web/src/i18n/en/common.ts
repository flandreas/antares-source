import { translator, type Catalog } from '..'

/** Words and messages shared by many parts of the UI. */
export const en = {
	ok: 'OK',
	cancel: 'Cancel',
	close: 'Close',
	yes: 'Yes',
	no: 'No',
	dismiss: 'Dismiss',
	back: 'Back',
	enterName: 'Please enter a name.',
	text: 'Text',
	toFinish: (keys: string) => `${keys} to finish`,
	thisView: 'This view',
	notShown: (what: string) => `${what} could not be shown.`,
	tryAgain: 'Try again',
	closeView: 'Close view',
	updateAvailable: 'A new version of Antares is available.',
	updateNeeded: 'Antares was updated. Reload to continue.',
	reload: 'Reload',
	/** The default name of a new circuit, numbered from 2 when taken */
	circuitName: (n: number) => (n === 1 ? 'Circuit' : `Circuit ${n}`),
} satisfies Catalog

export const t = translator('common', en)
