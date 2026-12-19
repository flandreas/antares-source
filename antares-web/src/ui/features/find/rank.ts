// Ranking of command palette entries for a query. Pure (no imports), so it is unit tested with `pnpm test`.

export interface Rankable {
	label: string
	/** Where the command lives, e.g. "Edit" or "Place component · Logic gates" */
	path: string
	enabled: boolean
	/** Listed only when searching, e.g. components to place */
	searchOnly?: boolean
	/** Other names that find it, e.g. a component's English name in the German UI (see [componentAliases]) */
	aliases?: string[]
	/** More words matched like [path], but not shown, e.g. the English name of a component's folder */
	keywords?: string
}

/** Whether a palette folder is the "Frequently used" one (which repeats components of other folders). */
export const isFrequentFolder = (name: string) => /^(frequently|häufig)/i.test(name)

/** Lower case, with umlauts spelled out, so "Zaehler" finds "Zähler". */
const fold = (text: string) => text.toLowerCase().replace(/[äöü]/g, (c) => ({ ä: 'ae', ö: 'oe', ü: 'ue' })[c] ?? c)

const words = (text: string) => fold(text.trim()).split(/\s+/).filter(Boolean)

/** [word] without a common German or English inflection, e.g. "Versionen" → "version", "circuits" → "circuit". */
const stem = (word: string) => (word.length > 4 ? word.replace(/(?:ern|en|er|es|e|n|s)$/, '') : word)

const nameWords = (name: string) => name.split(/[^\p{L}\p{N}]+/u).filter(Boolean)

/** [text] without hyphens, spaces and other separators, so "Flip-Flop", "flip flop" and "Flipflop" match. */
const compact = (text: string) => text.replace(/[^\p{L}\p{N}]+/gu, '')

/** Common names and abbreviations of components that their names don't contain, by a pattern of the English name. */
const ALIASES: Array<[RegExp, string]> = [
	[/demultiplexer/i, 'demux'],
	[/\bmultiplexer/i, 'mux'],
	[/flip-?flop|latch/i, 'ff flipflop'],
	[/^combiner$/i, 'merge bundle join bündel zusammenführen'],
	[/splitter/i, 'split bus'],
	[/7-segment/i, 'seven segment siebensegment'],
	[/16-segment/i, 'sixteen segment sechzehnsegment'],
	[/^switch$|push button|dip switch/i, 'schalter toggle button taster pushbutton'],
	[/^not$|inverter/i, 'inverter invert nicht'],
	[/^clock$/i, 'takt oscillator'],
	[/^circuit (input|output)$/i, 'pin port io'],
	[/exclusive or/i, 'exor eor'],
	[/^led$/i, 'lamp light lampe'],
]

/**
 * Other names that find a component: its English name (when the UI shows another) and common abbreviations, e.g.
 * "MUX" for a multiplexer or "Merge" for the combiner. Shared by the palette's search and the command search.
 */
export function componentAliases(name: string, english?: string): string[] {
	const aliases = english && english !== name ? [english] : []
	for (const [pattern, words] of ALIASES) if (pattern.test(english ?? name)) aliases.push(words)
	return aliases
}

/** The first score of fuzzy matches */
const FUZZY = 6

/** Whether the letters of [word] occur in [text] in order. */
function isSubsequence(word: string, text: string): boolean {
	let i = 0
	for (const c of text) if (c === word[i] && ++i === word.length) return true
	return word.length === 0
}

/**
 * How well [c] matches the query words [ws] (lower is better), or null if it doesn't match. Like the desktop's
 * `MenuCommandSearch` (all words in name or path, or the acronym), plus a fuzzy fallback where the letters of each word
 * occur in order.
 */
function score(c: Rankable, ws: string[], joined: string): number | null {
	let best = nameScore(c.label, fold(`${c.path} ${c.keywords ?? ''}`), ws, joined)
	for (const alias of c.aliases ?? []) {
		const s = nameScore(alias, '', ws, joined)
		// An alias is as good as the name, except for fuzzy matches, which would find too much in lists of words
		if (s !== null && s < FUZZY && (best === null || s < best)) best = s
	}
	return best
}

/** How well the [original] name and [path] match (see [score]). */
function nameScore(original: string, path: string, ws: string[], joined: string): number | null {
	const name = fold(original)
	const parts = nameWords(name)
	const acronym = parts.map((w) => w[0]).join('')
	if (name === joined) return 0
	if (name.startsWith(joined)) return 1
	// Every query word starts a word of the name, e.g. "flip d" for "D flip-flop"
	if (ws.every((w) => parts.some((p) => p.startsWith(w)))) return 2
	if (ws.every((w) => name.includes(w)) || compact(name).includes(compact(joined))) {
		// A short word inside another one is mostly chance ("and" in "Widerstand"), except in abbreviations ("NAND")
		const chance = ws.length === 1 && joined.length <= 3 && !nameWords(original).some((p) => p === p.toUpperCase() && fold(p).includes(joined))
		return chance ? 5 : 3
	}
	if (ws.length === 1 && acronym.startsWith(ws[0])) return 4
	if (ws.every((w) => name.includes(w) || path.includes(w) || acronym.startsWith(w))) return 5
	// Fuzzy: better when each word's first letter starts a word of the name
	if (ws.every((w) => isSubsequence(w, name))) return ws.every((w) => parts.some((p) => p[0] === w[0])) ? FUZZY : FUZZY + 1
	return null
}

/**
 * The commands matching [query], best first. Within one match quality, enabled commands come before disabled ones and
 * components to place before menu commands (typing a part's name usually means placing it). Fuzzy matches are only
 * listed when nothing matches better. Without a query, the commands that aren't search-only, those that can run now
 * first.
 */
export function rankCommands<T extends Rankable>(commands: T[], query: string): T[] {
	const ws = words(query)
	if (ws.length === 0) return commands.filter((c) => !c.searchOnly).sort((a, b) => Number(!a.enabled) - Number(!b.enabled))
	const joined = ws.join(' ')
	// Inflected words find their base form, a bit below a literal match ("Versionen" finds "Versionsverlauf")
	const stems = ws.map(stem)
	const stemmed = stems.some((s, i) => s !== ws[i])
	const scored: Array<[T, number]> = []
	for (const c of commands) {
		let s = score(c, ws, joined)
		if (stemmed && (s === null || s > 1)) {
			const t = score(c, stems, stems.join(' '))
			if (t !== null && t < FUZZY && (s === null || t + 1 < s)) s = t + 1
		}
		if (s !== null) scored.push([c, s * 4 + (c.enabled ? 0 : 2) + (c.searchOnly ? 0 : 1)])
	}
	scored.sort((a, b) => a[1] - b[1])
	const exact = scored.filter(([, s]) => s < FUZZY * 4)
	return (exact.length > 0 ? exact : scored).map(([c]) => c)
}

/** Makes the ids of [commands] unique (they are React keys), keeping the first occurrence's id. */
export function uniqueIds<T extends { id: string }>(commands: T[]): T[] {
	const seen = new Map<string, number>()
	return commands.map((c) => {
		const n = seen.get(c.id) ?? 0
		seen.set(c.id, n + 1)
		return n === 0 ? c : { ...c, id: `${c.id}#${n}` }
	})
}
