// Typed access to the Kotlin `WebFind` API (find in the displayed circuit or symbol).
import { engine } from '../../../core/engine'

export type FindMatch = 'contains' | 'startsWith' | 'entireWord'

export interface FindResult {
	count: number
	/** One-based index of the selected match, or 0 while all matches are selected */
	current: number
}

export const findApi = {
	/** Selects all components matching [text] (by ID, type or label). */
	async search(text: string, match: FindMatch, ignoreCase: boolean): Promise<FindResult> {
		return JSON.parse(await engine.api.find.search(text, match, ignoreCase)) as FindResult
	},

	/** Selects the next or previous match and brings it into view. */
	async navigate(forward: boolean): Promise<FindResult> {
		return JSON.parse(await engine.api.find.navigate(forward)) as FindResult
	},

	reset() {
		void engine.api.find.reset()
	},
}
