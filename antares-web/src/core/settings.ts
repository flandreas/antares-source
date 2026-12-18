// User settings the engine applies when it starts: the language and the circuit display preferences (Kotlin
// `WebDisplayPreferences`). Most display preferences are read once, so changing any of these restarts the editor.
import { language } from '../i18n'
import type { EngineSettings } from './protocol'

const DISPLAY_KEY = 'antares.displayPreferences'

/** The display preferences the user changed, by Kotlin property key (values as strings). */
export function readDisplayPreferences(): Record<string, string> {
	try {
		const stored: unknown = JSON.parse(localStorage.getItem(DISPLAY_KEY) ?? '{}')
		if (stored && typeof stored === 'object') {
			return Object.fromEntries(Object.entries(stored).filter((e): e is [string, string] => typeof e[1] === 'string'))
		}
	} catch {
		// Storage unavailable or damaged: the defaults apply
	}
	return {}
}

export function storeDisplayPreferences(preferences: Record<string, string>) {
	try {
		localStorage.setItem(DISPLAY_KEY, JSON.stringify(preferences))
	} catch {
		// Storage unavailable: applies to this session only
	}
}

/** The settings for this page's engine; changing them takes a reload (see restartEditor). */
export const engineSettings: EngineSettings = { language, preferences: readDisplayPreferences() }
