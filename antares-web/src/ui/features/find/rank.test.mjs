// Command palette ranking (run with `pnpm test`)
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { rankCommands, uniqueIds } from './rank.ts'

const cmd = (label, path, extra = {}) => ({ id: `${path}:${label}`, label, path, enabled: true, ...extra })
const place = (label, extra = {}) => cmd(label, 'Place component · Logic gates', { searchOnly: true, ...extra })
const labels = (list) => list.map((c) => `${c.label} · ${c.path}`)

const commands = [
	cmd('Export project (.acp)', 'Project'),
	cmd('Exclusive OR (XOR)', 'Edit › Change gate type', { enabled: false }),
	cmd('Exclusive NOR (XNOR)', 'Edit › Change gate type'),
	cmd('AND', 'Edit › Change gate type'),
	cmd('Random noise', 'Simulation › Noise'),
	place('Exclusive OR (XOR)'),
	place('Exclusive NOR (XNOR)'),
	place('NAND'),
	place('AND'),
]

test('a component named like the query comes before commands and fuzzy matches', () => {
	assert.deepEqual(labels(rankCommands(commands, 'xor')), [
		'Exclusive OR (XOR) · Place component · Logic gates',
		'Exclusive OR (XOR) · Edit › Change gate type',
		'Exclusive NOR (XNOR) · Place component · Logic gates',
		'Exclusive NOR (XNOR) · Edit › Change gate type',
		'Export project (.acp) · Project',
	])
	assert.deepEqual(labels(rankCommands(commands, 'and')).slice(0, 2), [
		'AND · Place component · Logic gates',
		'AND · Edit › Change gate type',
	])
})

test('without a query, search-only entries are hidden and runnable commands come first', () => {
	assert.deepEqual(labels(rankCommands(commands, ' ')), [
		'Export project (.acp) · Project',
		'Exclusive NOR (XNOR) · Edit › Change gate type',
		'AND · Edit › Change gate type',
		'Random noise · Simulation › Noise',
		'Exclusive OR (XOR) · Edit › Change gate type',
	])
})

test('words match word starts in any order', () => {
	const list = [place('D Flip-Flop'), place('JK Flip-Flop'), cmd('Delete', 'Edit')]
	assert.deepEqual(labels(rankCommands(list, 'flip d')), ['D Flip-Flop · Place component · Logic gates'])
})

test('repeated ids get a suffix', () => {
	const ids = uniqueIds([{ id: 'a' }, { id: 'b' }, { id: 'a' }, { id: 'a' }]).map((c) => c.id)
	assert.deepEqual(ids, ['a', 'b', 'a#1', 'a#2'])
})
