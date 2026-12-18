import { translator, type Catalog } from '..'

export const en = {
	show: 'AI Assistant',
	hide: 'Hide AI Assistant',
	toggle: 'Toggle AI assistant',
	title: 'AI Assistant',
	noApiKey: 'No OpenRouter API key configured. Enter your key in the assistant settings.',
	versionReason: 'Before AI changes',
	apply: 'Apply',
	dontApply: 'Don’t apply',
	cancelled: 'Request cancelled.',
	unexpected: 'Unexpected error while talking to the assistant.',
	// OpenRouter
	timedOut: 'the request timed out',
	unreachable: (reason: string) => `The assistant could not be reached: ${reason}`,
	unreadable: 'The assistant returned an unreadable response.',
	empty: 'The assistant returned an empty response.',
	rejectedKey: (status: number) => `OpenRouter rejected the API key (status ${status}). Check the key in the assistant settings.`,
	rateLimit: 'OpenRouter rate limit reached. Please try again in a moment.',
	status: (status: number) => `OpenRouter returned status ${status}.`,
	statusDetail: (status: number, detail: string) => `OpenRouter returned status ${status}: ${detail}`,
} satisfies Catalog

export const t = translator('ai', en)
