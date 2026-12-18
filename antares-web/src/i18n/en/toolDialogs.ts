import { translator, type Catalog } from '..'

export const en = {
	symbolTitle: (name: string) => `Symbol of “${name}”`,
	symbolEditor: 'Symbol editor',
	undo: (shortcut: string) => `Undo (${shortcut})`,
	redo: (shortcut: string) => `Redo (${shortcut})`,
	symbolHint: 'Changes apply only to this use of the sub-circuit.',
	cancel: 'Cancel',
	apply: 'Apply',
	close: 'Close',
	renameTitle: 'Rename inputs and outputs',
	zoomToPort: 'Zoom to the selected port',
	noPorts: 'This circuit has no inputs or outputs.',
	name: 'Name',
	type: 'Type',
	nameOf: (port: string) => `Name of ${port}`,
	embedTitle: 'Embed in a web page',
	theme: 'Theme',
	embedNote:
		'The HTML shows this circuit in the online viewer. It only works for projects that are published online, not for projects stored only in this browser.',
	copy: 'Copy',
	copied: 'Embed code copied',
} satisfies Catalog

export const t = translator('toolDialogs', en)
