import { translator, type Catalog } from '..'

export const en = {
	noCircuit: 'Open a circuit to define its parameters.',
	removeTitle: 'Remove parameter',
	removeMessage: (name: string) => `Remove the parameter “${name}”? Expressions using it will no longer evaluate. You can undo this.`,
	remove: 'Remove',
	definitions: 'Parameter definitions',
	newParameter: 'New parameter',
	emptyTitle: 'No parameters yet',
	emptyBefore: 'Parameters make this circuit generic. Define e.g. a bit width ',
	emptyMiddle: ' and use it as ',
	emptyAfter: ' in properties of its parts; each placed instance can then set its own value.',
	parameters: 'Parameters',
	parameter: (name: string) => `Parameter “${name}”`,
	readOnly: 'Parameters can only be changed in edit mode, for circuits of the project.',
	name: 'Name',
	type: 'Type',
	defaultValue: 'Default value',
	semantic: 'Semantic',
	none: 'None',
	description: 'Description',
	cancel: 'Cancel',
	apply: 'Apply',
	add: 'Add',
} satisfies Catalog

export const t = translator('paramsPanel', en)
