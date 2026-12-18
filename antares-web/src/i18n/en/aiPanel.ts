import { translator, type Catalog } from '..'

export const en = {
	title: 'AI Assistant',
	model: (model: string) => `Model: ${model}`,
	newConversationHint: 'New conversation – forget the conversation so far. The circuit is not changed.',
	newConversation: 'New conversation',
	settingsHint: 'Assistant settings – OpenRouter API key and model',
	settings: 'Assistant settings',
	close: 'Close',
	intro:
		'Ask about the open circuit, or describe what to build in it. The assistant can add, connect and delete components and change bit widths. Everything it changes can be undone with a single Undo.',
	thinking: 'Thinking…',
	placeholder: 'Describe what to build, or ask about the circuit',
	message: 'Message to the assistant',
	composerHint: 'Sent to OpenRouter · Enter to send',
	stopHint: 'Cancel the running request',
	stop: 'Stop',
	sendHint: 'Send (Enter)',
	send: 'Send',
	apiKey: 'OpenRouter API key',
	hideKey: 'Hide key',
	showKey: 'Show key',
	modelLabel: 'Model',
	privacy:
		'The key is stored only in this browser. Your messages and a description of the open circuit (its components and wires) are sent directly to OpenRouter.',
	getKey: 'Get a key',
	removeKey: 'Remove key',
	done: 'Done',
} satisfies Catalog

export const t = translator('aiPanel', en)
