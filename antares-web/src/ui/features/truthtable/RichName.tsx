// Names with rich-text indices, like the state columns of a table made from a state machine ("Z_1^(n+1)"): the
// desktop draws "_x" / "_(…)" as a subscript and "^x" / "^(…)" as a superscript (RichTextParser), so they are shown
// the same way here instead of as raw markup. Expressions contain no other "_" or "^", so they can use it too.
import type { ReactNode } from 'react'

const INDEX = /([_^])(?:\(([^()]*)\)|([^\s()_^]))/g

/** Splits [text] into plain runs and sub-/superscripts. */
function parts(text: string): Array<{ text: string; index?: 'sub' | 'sup' }> {
	const result: Array<{ text: string; index?: 'sub' | 'sup' }> = []
	let last = 0
	for (const m of text.matchAll(INDEX)) {
		if (m.index > last) result.push({ text: text.slice(last, m.index) })
		result.push({ text: m[2] ?? m[3], index: m[1] === '_' ? 'sub' : 'sup' })
		last = m.index + m[0].length
	}
	if (last < text.length) result.push({ text: text.slice(last) })
	return result
}

/** [text] in HTML, with its indices as <sub>/<sup>. */
export function RichName({ text }: { text: string }): ReactNode {
	if (!text.includes('_') && !text.includes('^')) return text
	return parts(text).map((p, i) => (p.index === 'sub' ? <sub key={i}>{p.text}</sub> : p.index === 'sup' ? <sup key={i}>{p.text}</sup> : p.text))
}

/** [text] inside an SVG <text>, with its indices as shifted <tspan>s. */
export function richSvgText(text: string): ReactNode {
	if (!text.includes('_') && !text.includes('^')) return text
	return parts(text).map((p, i) =>
		p.index ? (
			<tspan key={i} baselineShift={p.index === 'sub' ? '-25%' : '40%'} fontSize="75%">
				{p.text}
			</tspan>
		) : (
			<tspan key={i}>{p.text}</tspan>
		),
	)
}
