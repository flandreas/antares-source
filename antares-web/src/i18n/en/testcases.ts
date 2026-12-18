import { translator, type Catalog } from '..'

export const en = {
	tests: 'Tests',
	scenarios: 'Scenarios',
} satisfies Catalog

export const t = translator('testcases', en)
