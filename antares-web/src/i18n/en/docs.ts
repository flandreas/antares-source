import { translator, type Catalog } from '..'

export const en = {
	showDocumentation: 'Show documentation',
	documentationOf: (name: string) => `Documentation of “${name}”`,
	noDocumentation: 'This circuit has no documentation.',
	close: 'Close',
	openCircuit: 'Open a circuit to see its documentation.',
	mode: 'Documentation mode',
	write: 'Write',
	preview: 'Preview',
	readOnly: 'Read-only',
	openLarger: 'Open in a larger editor',
	placeholder:
		'Describe what this circuit does, its inputs and outputs…\n\nMarkdown is supported: # Heading, **bold**, *italic*, `code`, - lists, | tables |.',
	markdownLabel: 'Documentation (Markdown)',
	noDocumentationYet: 'No documentation yet',
	switchToWrite: 'Switch to Write to describe what this circuit does, and its inputs and outputs.',
	nothingToPreview: 'Nothing to preview yet.',
	savedHint: 'Markdown · changes are saved automatically',
	done: 'Done',
	tab: 'Docs',
	// Remote images in rendered Markdown
	blockedImage: (host: string) => `image from ${host}, click to load`,
	blockedImageAlt: (alt: string, host: string) => `${alt}: image from ${host}, click to load`,
	loadImage: (host: string) => `Load image from ${host}`,
} satisfies Catalog

export const t = translator('docs', en)
