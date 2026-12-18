// Loads the editor's code (Editor.tsx with all features) separately from the projects screen, which shows first.
import { useSyncExternalStore } from 'react'
import { loadEditorLanguage } from '../i18n'

type EditorModule = typeof import('./Editor')

/** The loaded editor module, or the error of the last attempt to load it */
let loaded: EditorModule | Error | null = null
let loading = false
const listeners = new Set<() => void>()

/** Starts loading the editor's code unless it is loading or there; a failed load is tried again. */
export function loadEditor() {
	if (loading || (loaded && !(loaded instanceof Error))) return
	loading = true
	// The editor's messages in the UI language come with its code
	Promise.all([import('./Editor'), loadEditorLanguage()]).then(
		([m]) => (loaded = m),
		(e: unknown) => (loaded = e instanceof Error ? e : new Error(String(e))),
	).finally(() => {
		loading = false
		listeners.forEach((l) => l())
	})
}

/** The editor module once loaded, or the error if loading failed. */
export function useEditorModule(): EditorModule | Error | null {
	return useSyncExternalStore(
		(l) => {
			listeners.add(l)
			return () => listeners.delete(l)
		},
		() => loaded,
	)
}

let mounted: () => void = () => {}
const mountedPromise = new Promise<void>((resolve) => (mounted = resolve))

/** Called by the editor once it is shown (its canvases bound and the last place restored). */
export const editorMounted = () => mounted()

/**
 * Resolves once the editor is shown. Actions of the projects screen that open a project wait for it: the editor
 * must be there first (it is usually loaded before the user acts).
 */
export function editorReady(): Promise<void> {
	loadEditor()
	return mountedPromise
}

/** Runs [task] once the browser is idle (or after a while); returns a function that cancels it. */
export function whenIdle(task: () => void): () => void {
	if (typeof requestIdleCallback === 'function') {
		const id = requestIdleCallback(task, { timeout: 1000 })
		return () => cancelIdleCallback(id)
	}
	const id = setTimeout(task, 100)
	return () => clearTimeout(id)
}
