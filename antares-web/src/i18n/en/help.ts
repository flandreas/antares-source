import { translator, type Catalog } from '..'

export const en = {
	help: 'Help',
	noHelpPage: 'There is no help page for this component.',
	noHelp: 'No help available',
	helpForComponent: 'Help for this component',
	helpForSelected: 'Help for selected component',
	userManual: 'User manual',
	reportIssue: 'Report an issue…',
} satisfies Catalog

export const t = translator('help', en)
