// The appearance and wiring preferences, which the editor needs when it starts (the dialog is in Preferences.tsx).
import { useSyncExternalStore } from 'react'
import { engine, type ConnectMethod } from '../core/engine'

export type ThemePreference = 'system' | 'light' | 'dark'

const THEME_KEY = 'antares.theme'
const LEGACY_DARK_KEY = 'antares.dark'
const CONNECT_KEY = 'antares.connectMethod'

/** Reads the saved appearance preference, migrating the legacy boolean key and defaulting to System for new users. */
export function readThemePreference(): ThemePreference {
	try {
		const stored = localStorage.getItem(THEME_KEY)
		if (stored === 'system' || stored === 'light' || stored === 'dark') return stored
		const legacy = localStorage.getItem(LEGACY_DARK_KEY)
		if (legacy === 'true') return 'dark'
		if (legacy === 'false') return 'light'
	} catch {
		// Storage unavailable
	}
	return 'system'
}

export function storeThemePreference(pref: ThemePreference) {
	try {
		localStorage.setItem(THEME_KEY, pref)
		localStorage.removeItem(LEGACY_DARK_KEY)
	} catch {
		// Storage unavailable
	}
}

const readConnectMethod = (): ConnectMethod => {
	try {
		return localStorage.getItem(CONNECT_KEY) === 'setPoints' ? 'setPoints' : 'autoLayout'
	} catch {
		return 'autoLayout'
	}
}

let connectMethod = readConnectMethod()
const connectListeners = new Set<() => void>()

/** The wire drawing method; dragging from pin to pin is the default in the browser. */
export const storedConnectMethod = () => connectMethod

/** The wire drawing method, re-rendering when the user changes it. */
export function useConnectMethod(): ConnectMethod {
	return useSyncExternalStore(
		(l) => {
			connectListeners.add(l)
			return () => connectListeners.delete(l)
		},
		() => connectMethod,
	)
}

export function setConnectMethod(method: ConnectMethod) {
	try {
		localStorage.setItem(CONNECT_KEY, method)
	} catch {
		// Storage unavailable: applies to this session only
	}
	connectMethod = method
	engine.setConnectMethod(method)
	connectListeners.forEach((l) => l())
}
