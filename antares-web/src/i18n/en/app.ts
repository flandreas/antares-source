import { formatNumber, translator, type Catalog } from '..'

/** The app frame: start screens, the empty editor, the status bar and the About dialog. */
export const en = {
	openedElsewhere: 'Antares was opened in another tab',
	openElsewhere: 'Antares is open in another tab',
	oneTabOnly:
		"Only one tab can edit your projects at a time, so that they don't overwrite each other. This tab continues when the other one is closed.",
	useHere: 'Use here',
	editorStopped: 'The editor stopped',
	editorCouldNotStart: 'The editor could not start',
	reload: 'Reload',
	noCircuitOpen: 'No circuit open',
	skipToEditor: 'Skip to editor',
	noCircuitHint: 'Select a circuit from the project tree, or create a new one to start building.',
	newCircuit: 'New circuit',
	somethingWentWrong: 'Something went wrong',
	dialogNotShown: 'This dialog could not be shown.',
	aboutTitle: 'About Antares',
	aboutSummary: 'A digital and analog circuit editor and simulator for learning how computers work.',
	aboutWeb:
		'This web editor runs the same Kotlin core as Antares Desktop. Projects are stored in this browser; export them as .acp files to open them in the desktop application.',
	documentation: 'Documentation',
	website: 'Website',
	reportIssue: 'Report an issue',
	projectNotFound:
		"The project of this link isn't in this browser. Projects are stored in the browser they were made in: import the project's .acp file to open it here.",
	libraryNotFound:
		"The library of this link isn't in this browser. Libraries are stored in the browser they were made in: import the library's .acl file to open it here.",
	itemNotFound: 'That circuit is no longer in the project.',
	projectGone: 'This project no longer exists.',
	libraryGone: 'This library no longer exists.',

	// Status bar
	editingDocument: (kind: string, name: string) => `Editing ${kind} “${name}” · changes are saved automatically`,
	simulationPaused: 'Simulation paused',
	simulating: 'Simulating · click switches and buttons · double-click a sub-circuit to look inside',
	simulatingTouch: 'Simulating · tap switches and buttons · double-tap a sub-circuit to look inside',
	viewingSubCircuit: 'Viewing a sub-circuit — press Esc to go back',
	viewingSubCircuitTouch: 'Viewing a sub-circuit — the arrow at the top left goes back',
	editingSymbol: 'Editing the symbol used when this circuit is placed in other circuits',
	itemsSelected: (n: number) => `${formatNumber(n)} items selected`,
	wireSelected: (key: string) => `Drag to reroute · ${key} to remove`,
	rotatableSelected: (key: string) => `R to rotate · ${key} to remove · drag to move`,
	componentSelected: (key: string) => `${key} to remove · drag to move`,
	wireSelectedTouch: 'Drag to reroute · touch and hold for more',
	componentSelectedTouch: 'Drag to move · touch and hold for more',
	idle: (wiring: string) => `Drag components from the palette · ${wiring}`,
	toggleSidebar: 'Toggle sidebar',
	sidebar: 'Sidebar',
	cantSave: 'Changes can’t be saved in this browser right now · retrying',
	cantStore: 'This browser doesn’t let Antares store projects · export to keep your work',
	exportLibrary: 'Export library',
	exportProject: 'Export project',
	showIssues: 'Show the issues',
	issues: (n: number) => (n === 1 ? '1 issue' : `${formatNumber(n)} issues`),
	toggleInspector: 'Toggle inspector',
	inspector: 'Inspector',
} satisfies Catalog

export const t = translator('app', en)
