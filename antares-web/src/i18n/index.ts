// Message catalogs of the React UI. Each area of the UI has an English catalog in `en/<area>.ts`, bundled with the
// code that uses it, and a German one in `de/<area>.ts`. The German catalogs load only when the UI is German, in two
// chunks: the page shell's before the UI renders (see loadLanguage), the editor's with its code (loadEditorLanguage).
// The language is fixed for a page: changing it reloads the editor.
//
// A message is a string, or a function for messages with values (interpolation, plurals):
//   export const en = { save: 'Save', items: (n: number) => (n === 1 ? '1 item' : `${formatNumber(n)} items`) } satisfies Catalog
//   export const t = translator('area', en)
//   t('save'), t('items', 3)
// German catalogs are typed against the English ones, so `tsc` reports missing, extra or mistyped translations.

import type { default as German } from './de'

export type Language = 'en' | 'de'
export type LanguagePreference = 'system' | Language

type Message = string | ((...args: never[]) => string)
export type Catalog = Record<string, Message>

/** The translation of English catalog [C]: the same keys, with functions taking the same parameters. */
export type Translation<C extends Catalog> = { [K in keyof C]: C[K] extends string ? string : C[K] }

type Area = keyof typeof German

const LANGUAGE_KEY = 'antares.language'

export function readLanguagePreference(): LanguagePreference {
	try {
		const stored = localStorage.getItem(LANGUAGE_KEY)
		if (stored === 'en' || stored === 'de') return stored
	} catch {
		// Storage unavailable
	}
	return 'system'
}

export function storeLanguagePreference(pref: LanguagePreference) {
	try {
		if (pref === 'system') localStorage.removeItem(LANGUAGE_KEY)
		else localStorage.setItem(LANGUAGE_KEY, pref)
	} catch {
		// Storage unavailable
	}
}

/** The browser's preferred language among the supported ones, English if none is. */
export function systemLanguage(): Language {
	const languages = navigator.languages?.length ? navigator.languages : [navigator.language]
	for (const tag of languages) {
		const code = tag.slice(0, 2).toLowerCase()
		if (code === 'de' || code === 'en') return code
	}
	return 'en'
}

/** The language of the UI and the editor engine during this page's lifetime. */
export const language: Language = (() => {
	const pref = readLanguagePreference()
	return pref === 'system' ? systemLanguage() : pref
})()

/**
 * The locale for numbers and dates: the browser's if it's of the UI language (e.g. de-CH, en-GB), otherwise the UI
 * language's own (de, en), never the formats of another language.
 */
export const locale: string = navigator.language?.toLowerCase().startsWith(language) ? navigator.language : language

let translations: Partial<Record<Area, Catalog>> = {}
let loaded = language === 'en'

/**
 * Adds the German catalogs of [chunk] once it has loaded. The chunks load concurrently, so each merges into the
 * translations as they are when it arrives (never into a copy taken before the wait, which would drop another
 * chunk's catalogs that arrived meanwhile).
 */
async function addCatalogs(chunk: () => Promise<{ default: Partial<Record<Area, Catalog>> }>): Promise<void> {
	if (language !== 'de') return
	try {
		const catalogs = (await chunk()).default
		translations = { ...translations, ...catalogs }
	} catch (e) {
		console.warn('The translations could not be loaded, using English:', e)
	}
}

/** Loads the UI language's catalogs of the page shell; called once before the UI renders. */
export async function loadLanguage(): Promise<void> {
	document.documentElement.lang = language
	await addCatalogs(() => import('./de/start'))
	loaded = true
}

/** Loads the UI language's catalogs of the editor, before its code runs (see ui/editorLoader.ts). */
export const loadEditorLanguage = (): Promise<void> => addCatalogs(() => import('./de/editor'))

/**
 * Returns the message lookup of [area], whose English catalog is [en]: `t(key, ...values)`. Falls back to English
 * if the language's catalogs failed to load.
 */
export function translator<C extends Catalog>(area: Area, en: C) {
	return <K extends keyof C & string>(key: K, ...args: C[K] extends (...a: infer P) => string ? P : []): string => {
		// Messages must be looked up when shown, not when a module loads (which is before the catalogs are there)
		if (!loaded) console.error(`Message ${area}.${key} was looked up before the catalogs loaded`)
		const message = (translations[area] as C | undefined)?.[key] ?? en[key]
		return typeof message === 'function' ? (message as (...a: unknown[]) => string)(...args) : (message as string)
	}
}

const numberFormat = new Intl.NumberFormat(locale)

/** [n] with the locale's digit grouping, e.g. 65’536 in Swiss German, 65,536 in English. */
export const formatNumber = (n: number): string => numberFormat.format(n)

let percentFormat: Intl.NumberFormat | null = null
/** Formats [fraction] (1 = 100 %) as a whole percentage in the UI's locale, e.g. "87 %" in German. */
export const formatPercent = (fraction: number): string =>
	(percentFormat ??= new Intl.NumberFormat(locale, { style: 'percent', maximumFractionDigits: 0 })).format(fraction)
