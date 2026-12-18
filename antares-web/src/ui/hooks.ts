import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from 'react'
import type { AttachOptions } from '../core/canvasHost'
import { engine } from '../core/engine'
import { language } from '../i18n'

/** Re-renders the component whenever the editor reports a change. Prefer [useEngine], which re-renders less. */
export function useEngineVersion(): number {
	return useSyncExternalStore(engine.subscribe, () => engine.version)
}

/**
 * A value read from the engine (e.g. `() => engine.state`), re-rendering the component only when it changes.
 * [read] must return the same object while nothing changed, as the engine's getters do.
 */
export function useEngine<T>(read: () => T): T {
	return useSyncExternalStore(engine.subscribe, read)
}

/** The editor state; components re-render when it changes. */
export const useEditorState = () => useEngine(() => engine.state)

/**
 * The result of the Kotlin query method at [path] (e.g. 'simulation.state'), kept up to date by the engine,
 * parsed from JSON. `undefined` until the first result arrived.
 */
export function useQuery<T>(path: string, ...args: unknown[]): T | undefined {
	const segments = path.split('.')
	const argsKey = JSON.stringify(args)
	useEffect(() => engine.watch(segments, args), [path, argsKey]) // eslint-disable-line react-hooks/exhaustive-deps
	return useEngine(() => engine.value<T>(segments, args))
}

/**
 * A ref for a `<canvas>` that the engine draws, bound with the Kotlin method at [path] (e.g. 'bindSideCanvas')
 * called with [args] and the canvas. Each canvas element is handed over once and released when it unmounts.
 */
export function useEngineCanvas(path: string, args: unknown[] = [], options?: AttachOptions): (canvas: HTMLCanvasElement | null) => void {
	const detach = useRef<(() => void) | null>(null)
	const latest = useRef({ path, args, options })
	latest.current = { path, args, options }
	return useCallback((canvas: HTMLCanvasElement | null) => {
		detach.current?.()
		detach.current = null
		if (canvas) {
			const { path, args, options } = latest.current
			detach.current = engine.attachCanvas(canvas, path.split('.'), args, options)
		}
	}, [])
}

/** Whether the primary pointer is a finger, where keyboard shortcuts and modifier keys aren't available. */
export const isTouch = window.matchMedia('(pointer: coarse)').matches

/** Whether the platform uses ⌘ (macOS) rather than Ctrl as primary modifier. */
export const isMac = /Mac|iPhone|iPad/.test(navigator.platform)

/** Formats a shortcut like "Mod+Shift+Z" for display. */
export function formatShortcut(shortcut: string): string {
	return shortcut
		.split('+')
		.map((part) => {
			if (part === 'Mod') return isMac ? '⌘' : language === 'de' ? 'Strg' : 'Ctrl'
			if (part === 'Shift') return isMac ? '⇧' : 'Shift'
			if (part === 'Ctrl') return !isMac && language === 'de' ? 'Strg' : 'Ctrl'
			if (part === 'Alt') return isMac ? '⌥' : 'Alt'
			if (part === 'Enter') return isMac ? '↩' : 'Enter'
			if (part === 'Backspace') return isMac ? '⌫' : 'Backspace'
			if (part === 'Space') return language === 'de' ? 'Leertaste' : 'Space'
			return part
		})
		.join(isMac ? '' : '+')
}

/** Persists a small piece of UI state in localStorage. */
/** Whether the media [query] (e.g. `(max-width: 860px)`) currently matches. */
export function useMediaQuery(query: string): boolean {
	const [matches, setMatches] = useState(() => window.matchMedia(query).matches)
	useEffect(() => {
		const media = window.matchMedia(query)
		const onChange = () => setMatches(media.matches)
		onChange()
		media.addEventListener('change', onChange)
		return () => media.removeEventListener('change', onChange)
	}, [query])
	return matches
}

export function useStoredState<T>(key: string, initial: T): [T, (value: T) => void] {
	const [value, setValue] = useState<T>(() => {
		try {
			const stored = localStorage.getItem(key)
			return stored === null ? initial : (JSON.parse(stored) as T)
		} catch {
			return initial
		}
	})
	useEffect(() => {
		try {
			localStorage.setItem(key, JSON.stringify(value))
		} catch {
			// Storage unavailable
		}
	}, [key, value])
	return [value, setValue]
}

/** Returns whether the user is typing into a form field, where editor shortcuts must not apply. */
export function isTypingTarget(target: EventTarget | null): boolean {
	if (!(target instanceof HTMLElement)) return false
	return target.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)
}

/** The current UI theme ("light" or "dark"), updated when `data-theme` on the root element changes. */
export function useThemeName(): string {
	return useSyncExternalStore(
		(onChange) => {
			const observer = new MutationObserver(onChange)
			observer.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] })
			return () => observer.disconnect()
		},
		() => document.documentElement.dataset.theme ?? 'light',
	)
}
