import { translator, type Catalog } from '..'

export const en = {
	today: (time: string) => `Today, ${time}`,
	beforeRestoring: 'Before restoring',
	couldNotRestore: 'This version could not be restored.',
	theCircuit: 'the circuit',
	restored: (name: string) => `Restored “${name}”`,
	restoredAsOf: (name: string, when: string) => `Restored “${name}” as of ${when}`,
	deletedCircuits: 'Deleted circuits',
	historyOf: (name: string) => `Version history of “${name}”`,
	noDeleted: 'No deleted circuits of this project are kept in this browser.',
	noVersions:
		'No earlier versions yet. While you edit, a version is kept every few minutes and when you close the circuit, and before changes such as removing many parts, extracting a sub-circuit or applying AI suggestions.',
	unnamed: 'Unnamed circuit',
	deleted: (when: string) => `Deleted ${when}`,
	versions: 'Versions',
	reasonAutosave: 'Autosave',
	reasonBeforeRemoval: 'Before removing parts',
	reasonOnLeaving: 'Last state when closed',
	reasonDeleted: 'Before deleting',
	noPreview: 'No preview',
	emptyCircuit: 'Empty circuit',
	previewAlt: 'Preview of the selected version',
	restoreAddsNote: 'Restoring adds the circuit to the project again.',
	restoreReplacesNote: (shortcut: string) => `Restoring replaces the circuit; Undo (${shortcut}) brings it back.`,
	close: 'Close',
	cancel: 'Cancel',
	restoreCircuit: 'Restore circuit',
	restoreVersion: 'Restore this version',
} satisfies Catalog

export const t = translator('historyDialog', en)
