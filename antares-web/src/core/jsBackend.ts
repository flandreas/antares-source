// Kotlin/JS engine backend adapter: wraps the top-level dispatcher exports from `jabbah-antares`
// into the shared EngineBackend interface (identical to the Kotlin/WasmJs exports).
import * as lib from 'jabbah-antares'
import type { EngineBackend } from './engineHost'

export function createJsBackend(): EngineBackend {
	const web = lib.io.antarescircuit.antares.web
	return {
		kind: 'js',
		createAntaresEditor: web.createAntaresEditor,
		startAntaresEditor: web.startAntaresEditor,
		callAntares: web.callAntares,
		callAntaresAsync: web.callAntaresAsync,
		bindAntaresCanvas: web.bindAntaresCanvas as EngineBackend['bindAntaresCanvas'],
	}
}
