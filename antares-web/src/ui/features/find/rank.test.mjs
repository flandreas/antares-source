// Command palette ranking (run with `pnpm test`)
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { componentAliases, rankCommands, uniqueIds } from './rank.ts'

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

test('a component named like the query comes before commands; fuzzy matches only when nothing else matches', () => {
	assert.deepEqual(labels(rankCommands(commands, 'xor')), [
		'Exclusive OR (XOR) · Place component · Logic gates',
		'Exclusive OR (XOR) · Edit › Change gate type',
	])
	assert.deepEqual(labels(rankCommands(commands, 'xnr')), [
		'Exclusive NOR (XNOR) · Place component · Logic gates',
		'Exclusive NOR (XNOR) · Edit › Change gate type',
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

// German components with their English names, as the palette gives them
const german = (label, en, folder = 'Logikgatter', keywords) =>
	place(label, { path: `Komponente platzieren · ${folder}`, keywords, aliases: componentAliases(label, en) })
const de = [
	german('Und', 'AND'),
	german('Nicht-Und', 'NAND'),
	german('Pull-Widerstand', 'Pull Resistor', 'Netz'),
	german('Taktgeber', 'Clock', 'Eingabe'),
	german('Verteiler', 'Splitter', 'Netz'),
	german('Konzentrierer', 'Combiner', 'Netz'),
	german('D-Flipflop', 'D Flip-Flop', 'Flipflops'),
	german('2:1 Multiplexer', '2:1 Multiplexer', 'Auswahl'),
	german('RAM', undefined, 'Speicher', 'Memory'),
]

test('German components are found by their English names, aliases, spelling variants and English folders', () => {
	const first = (q) => labels(rankCommands(de, q))[0]?.split(' · ')[0]
	assert.equal(first('AND'), 'Und')
	assert.equal(first('nand'), 'Nicht-Und')
	assert.equal(first('clock'), 'Taktgeber')
	assert.equal(first('Splitter'), 'Verteiler')
	assert.equal(first('merge'), 'Konzentrierer')
	assert.equal(first('Flip-Flop'), 'D-Flipflop')
	assert.equal(first('flip flop'), 'D-Flipflop')
	assert.equal(first('mux'), '2:1 Multiplexer')
	assert.equal(first('memory'), 'RAM')
	assert.equal(first('speicher'), 'RAM')
})

test('a short word inside another word ranks below abbreviations containing it', () => {
	assert.deepEqual(
		labels(rankCommands([...de].reverse(), 'AND')).map((l) => l.split(' · ')[0]),
		['Und', 'Nicht-Und', 'Pull-Widerstand'],
	)
})

test('inflected and spelled-out words find their base form', () => {
	const list = [cmd('Versionsverlauf…', 'Projekt'), cmd('Version kopieren', 'Bearbeiten'), place('Zähler 4 Bit'), cmd('Neue Schaltung…', 'Neu')]
	assert.deepEqual(labels(rankCommands(list, 'Versionen')).map((l) => l.split(' · ')[0]), ['Versionsverlauf…', 'Version kopieren'])
	assert.equal(labels(rankCommands(list, 'Zaehler'))[0]?.split(' · ')[0], 'Zähler 4 Bit')
	assert.equal(labels(rankCommands(list, 'schaltungen'))[0]?.split(' · ')[0], 'Neue Schaltung…')
})
