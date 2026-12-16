// Queries read outside React rendering of a watching component (menu entries, keyboard shortcuts).
import { engine } from '../../../core/engine'

/**
 * Watches the Kotlin query at [path] (e.g. 'help.selectionUrl') for the whole session, starting with the engine's
 * first update, and returns a function reading its latest value synchronously (undefined until it arrived).
 */
export function sessionQuery<T>(path: string): () => T | undefined {
	const segments = path.split('.')
	// The engine can only be watched once it runs; it notifies its subscribers from then on
	const unsubscribe = engine.subscribe(() => {
		unsubscribe()
		engine.watch(segments)
	})
	return () => engine.value<T>(segments)
}
