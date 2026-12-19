// When circuit versions are kept (run with `pnpm test`)
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { AUTOSAVE, BEFORE_REMOVAL, History, ON_LEAVING, byteSize, componentCount } from './history.ts'

/** A circuit file with [n] parts in its drawing, and a symbol with 3 figures that don't count. */
const circuit = (n) => `<metaGraph _id='0'><graph><graphStorable _id='1'><view><graphView _id='2'><netViews/>${
	n === 0 ? '<components/>' : `<components>${Array.from({ length: n }, (_, i) => `<andView _id='${10 + i}' id='${i + 1}' x='0'/>`).join('')}</components>`
}</graphView></view></graphStorable></graph><container><containerDrawing _id='3'><components><rectangle _id='4' id='1'/><label _id='5' id='2'/><originIndicator _id='6' id='3'/></components></containerDrawing></container></metaGraph>`

/** A history that records what it keeps instead of storing it. */
function recordingHistory() {
	const history = new History()
	const kept = []
	history.add = (path, content, reason) => {
		kept.push({ path, n: componentCount(content), reason })
		return Promise.resolve(1)
	}
	return { history, kept }
}

const path = 'projects/p/c.cir'

test('counts the parts of the circuit, not of its symbol', () => {
	assert.equal(componentCount(circuit(0)), 0)
	assert.equal(componentCount(circuit(5)), 5)
})

test('keeps the version before removing most parts, also within the autosave interval', () => {
	const { history, kept } = recordingHistory()
	history.beforeWrite(path, circuit(10), circuit(11))
	history.beforeWrite(path, circuit(11), circuit(12))
	assert.deepEqual(kept, [{ path, n: 10, reason: AUTOSAVE }])
	history.beforeWrite(path, circuit(12), circuit(0))
	assert.deepEqual(kept.at(-1), { path, n: 12, reason: BEFORE_REMOVAL })
	// Removing a part or two is left to undo and autosave
	history.beforeWrite(path, circuit(20), circuit(19))
	assert.equal(kept.length, 2)
})

test('keeps the last state when a changed circuit is closed', () => {
	const { history, kept } = recordingHistory()
	history.left(path, circuit(3))
	assert.equal(kept.length, 0, 'unchanged')
	history.beforeWrite(path, circuit(3), circuit(4))
	history.left(path, circuit(4))
	assert.deepEqual(kept.at(-1), { path, n: 4, reason: ON_LEAVING })
	history.left(path, circuit(4))
	assert.equal(kept.length, 2, 'only once')
})

test('keeps circuits with only texts or images, but not empty ones', () => {
	const { history, kept } = recordingHistory()
	history.beforeWrite(path, circuit(0), circuit(1))
	assert.equal(kept.length, 0)
	history.beforeWrite('projects/p/d.cir', circuit(1), circuit(2))
	assert.equal(kept.length, 1)
})

test('measures versions in UTF-8 bytes', () => {
	for (const text of ['', 'abc', 'Größe', '≥1 & ¬', 'emoji 🔌', '\ud800 lone']) assert.equal(byteSize(text), new TextEncoder().encode(text).length, text)
})
