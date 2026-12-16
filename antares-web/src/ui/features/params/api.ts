// Typed access to the Kotlin `WebParams` API (parameter definitions of the open circuit).
import { engine } from '../../../core/engine'
import { useQuery } from '../../hooks'

export interface ParamChoice {
	id: string
	label: string
	color: string | null
}

export interface ParamType {
	/** Technical name, e.g. "Long" or "bitWidth" */
	id: string
	label: string
	/** Default value of a new definition */
	initial: string
	/** Selectable values (bit widths, light colors), or null for text input */
	choices: ParamChoice[] | null
}

export interface ParamDefinition {
	name: string
	type: string
	typeLabel: string
	/** The default value as ID, see `ParamType.choices` */
	value: string
	valueLabel: string
	/** Custom name of the semantic, or null */
	semantic: string | null
	semanticLabel: string
	description: string
}

export interface ParamDefinitions {
	editable: boolean
	types: ParamType[]
	semantics: { id: string; label: string }[]
	items: ParamDefinition[]
}

export interface ParamDraft {
	name: string
	type: string
	value: string
	semantic: string
	description: string
}

/** The parameter definitions of the open circuit, `null` without circuit, undefined until loaded. */
export function useParamDefinitions(): ParamDefinitions | null | undefined {
	return useQuery<ParamDefinitions | null>('hdl.params.definitions')
}

/** Resolves once the engine pushed the results of the last call (or soon, if nothing changed). */
function nextUpdate(): Promise<void> {
	return new Promise((resolve) => {
		const done = () => {
			unsubscribe()
			clearTimeout(timer)
			resolve()
		}
		const unsubscribe = engine.subscribe(done)
		const timer = setTimeout(done, 250)
	})
}

export const paramsApi = {
	/**
	 * Adds (empty [originalName]) or replaces a definition; returns an error message or null.
	 * Resolves after the definitions were updated, so a renamed definition can be selected right away.
	 */
	async save(originalName: string, d: ParamDraft): Promise<string | null> {
		const error = await engine.api.hdl.params.save(originalName, d.name, d.type, d.value, d.semantic, d.description)
		if (error) return error
		await nextUpdate()
		return null
	},

	remove(name: string) {
		void engine.api.hdl.params.remove(name)
	},
}
