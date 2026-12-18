// Ranking of command palette entries for a query. Pure (no imports), so it is unit tested with `pnpm test`.

export interface Rankable {
	label: string
	/** Where the command lives, e.g. "Edit" or "Place component · Logic gates" */
	path: string
	enabled: boolean
	/** Listed only when searching, e.g. components to place */
	searchOnly?: boolean
}

/** Whether a palette folder is the "Frequently used" one (which repeats components of other folders). */
export const isFrequentFolder = (name: string) => /^(frequently|häufig)/i.test(name)

const words = (text: string) => text.trim().toLowerCase().split(/\s+/).filter(Boolean)

const nameWords = (name: string) => name.split(/[^\p{L}\p{N}]+/u).filter(Boolean)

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
	const name = c.label.toLowerCase()
	const path = c.path.toLowerCase()
	const parts = nameWords(name)
	const acronym = parts.map((w) => w[0]).join('')
	if (name === joined) return 0
	if (name.startsWith(joined)) return 1
	// Every query word starts a word of the name, e.g. "flip d" for "D flip-flop"
	if (ws.every((w) => parts.some((p) => p.startsWith(w)))) return 2
	if (ws.every((w) => name.includes(w))) return 3
	if (ws.length === 1 && acronym.startsWith(ws[0])) return 4
	if (ws.every((w) => name.includes(w) || path.includes(w) || acronym.startsWith(w))) return 5
	// Fuzzy: better when each word's first letter starts a word of the name
	if (ws.every((w) => isSubsequence(w, name))) return ws.every((w) => parts.some((p) => p[0] === w[0])) ? 6 : 7
	return null
}

/**
 * The commands matching [query], best first. Within one match quality, enabled commands come before disabled ones and
 * components to place before menu commands (typing a part's name usually means placing it). Without a query, the
 * commands that aren't search-only, those that can run now first.
 */
export function rankCommands<T extends Rankable>(commands: T[], query: string): T[] {
	const ws = words(query)
	if (ws.length === 0) return commands.filter((c) => !c.searchOnly).sort((a, b) => Number(!a.enabled) - Number(!b.enabled))
	const joined = ws.join(' ')
	const scored: Array<[T, number]> = []
	for (const c of commands) {
		const s = score(c, ws, joined)
		if (s !== null) scored.push([c, s * 4 + (c.enabled ? 0 : 2) + (c.searchOnly ? 0 : 1)])
	}
	return scored.sort((a, b) => a[1] - b[1]).map(([c]) => c)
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
