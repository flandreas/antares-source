import { useEffect, useState, useSyncExternalStore } from 'react'
import { engine, type ConnectMethod } from '../core/engine'
import { readDisplayPreferences, storeDisplayPreferences } from '../core/settings'
import {
	language,
	readLanguagePreference,
	storeLanguagePreference,
	systemLanguage,
	type Language,
	type LanguagePreference,
} from '../i18n'
import { t } from '../i18n/en/preferences'
import { DialogFrame } from './Dialogs'
import { formatShortcut, isTouch } from './hooks'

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

function setConnectMethod(method: ConnectMethod) {
	try {
		localStorage.setItem(CONNECT_KEY, method)
	} catch {
		// Storage unavailable: applies to this session only
	}
	connectMethod = method
	engine.setConnectMethod(method)
	connectListeners.forEach((l) => l())
}

/**
 * How to wire with [method], for hints. Wires are branched by ending a new wire on them, or by starting one on
 * the wire with Alt held (without Alt, dragging a wire moves its segment).
 */
export function wiringHints(method: ConnectMethod) {
	const alt = formatShortcut('Alt')
	return method === 'setPoints'
		? {
				connect: t('setPointsConnect'),
				branch: isTouch ? t('setPointsBranchTouch') : t('setPointsBranch', alt),
				status: t('setPointsStatus'),
				connectKeys: t('setPointsConnectKeys'),
				branchKeys: t('setPointsBranchKeys', alt),
			}
		: {
				connect: t('autoLayoutConnect'),
				branch: isTouch ? t('autoLayoutBranchTouch') : t('autoLayoutBranch', alt),
				status: t('autoLayoutStatus'),
				connectKeys: t('autoLayoutConnectKeys'),
				branchKeys: t('autoLayoutBranchKeys', alt),
			}
}

/** A circuit display preference as the Kotlin `WebDisplayPreferences` describes it; booleans have no choices. */
interface DisplayPreference {
	key: string
	label: string
	value: string
	choices: { id: string; label: string }[] | null
}

/** Languages by their own names, which aren't translated. */
const LANGUAGE_NAMES: Record<Language, string> = { en: 'English', de: 'Deutsch' }

/** Saves all changes and reloads the editor, which reopens the open project and circuit. */
async function restartEditor() {
	await engine.flush()
	location.reload()
}

export function PreferencesDialog({
	theme,
	systemDark,
	onThemeChange,
	onClose,
}: {
	theme: ThemePreference
	systemDark: boolean
	onThemeChange: (theme: ThemePreference) => void
	onClose: () => void
}) {
	const method = useConnectMethod()
	const alt = formatShortcut('Alt')
	const [languagePref, setLanguagePref] = useState(readLanguagePreference)
	const [display, setDisplay] = useState<DisplayPreference[] | null | 'failed'>(null)
	// Display preferences changed in this dialog, applied by restarting
	const [changes, setChanges] = useState<Record<string, string>>({})

	useEffect(() => {
		engine.api.displayPreferences().then(
			(json) => setDisplay(JSON.parse(json) as DisplayPreference[]),
			() => setDisplay('failed'),
		)
	}, [])

	const displayChanged =
		Array.isArray(display) && display.some((p) => changes[p.key] !== undefined && changes[p.key] !== p.value)
	const languageChanged = (languagePref === 'system' ? systemLanguage() : languagePref) !== language
	const restart = displayChanged || languageChanged

	const close = () => {
		storeLanguagePreference(languagePref)
		if (displayChanged) storeDisplayPreferences({ ...readDisplayPreferences(), ...changes })
		if (restart) void restartEditor()
		else onClose()
	}

	const valueOf = (p: DisplayPreference) => changes[p.key] ?? p.value
	const change = (key: string, value: string) => setChanges((c) => ({ ...c, [key]: value }))

	return (
		<DialogFrame title={t('title')} onCancel={close}>
			<div className="dialog-body prefs">
				<fieldset>
					<legend>{t('general')}</legend>
					<label className="prefs-row">
						<span>{t('language')}</span>
						<select
							className="input select"
							value={languagePref}
							onChange={(e) => setLanguagePref(e.target.value as LanguagePreference)}
						>
							<option value="system">{t('systemDefault', LANGUAGE_NAMES[systemLanguage()])}</option>
							<option value="en">{LANGUAGE_NAMES.en}</option>
							<option value="de">{LANGUAGE_NAMES.de}</option>
						</select>
					</label>
					<div className="prefs-row" role="radiogroup" aria-label={t('appearance')}>
						<span>{t('appearance')}</span>
						<div className="segmented prefs-segmented">
							{(['system', 'light', 'dark'] as const).map((value) => (
								<button
									key={value}
									type="button"
									role="radio"
									aria-checked={theme === value}
									className={theme === value ? 'selected' : undefined}
									title={value === 'system' ? t('systemHint', systemDark) : undefined}
									onClick={() => onThemeChange(value)}
								>
									{t(value)}
								</button>
							))}
						</div>
					</div>
				</fieldset>
				<fieldset>
					<legend>{t('wires')}</legend>
					<label className="radio">
						<input type="radio" name="connect-method" checked={method === 'autoLayout'} onChange={() => setConnectMethod('autoLayout')} />
						<span>
							<strong>{t('dragPins')}</strong>
							<span className="subtle">
								{t('dragPinsHint')}
								{isTouch ? '' : t('dragPinsAlt', alt)}
							</span>
						</span>
					</label>
					<label className="radio">
						<input type="radio" name="connect-method" checked={method === 'setPoints'} onChange={() => setConnectMethod('setPoints')} />
						<span>
							<strong>{t('clickPins')}</strong>
							<span className="subtle">
								{t('clickPinsHint')}
								{isTouch ? '' : t('clickPinsAlt', alt)}
							</span>
						</span>
					</label>
				</fieldset>
				<fieldset>
					<legend>{t('display')}</legend>
					{display === 'failed' && <p className="subtle">{t('displayUnavailable')}</p>}
					{Array.isArray(display) &&
						display.map((p) =>
							p.choices ? (
								<label key={p.key} className="prefs-row">
									<span>{p.label}</span>
									<select className="input select" value={valueOf(p)} onChange={(e) => change(p.key, e.target.value)}>
										{p.choices.map((c) => (
											<option key={c.id} value={c.id}>
												{c.label}
											</option>
										))}
									</select>
								</label>
							) : (
								<label key={p.key} className="prefs-check">
									<input
										type="checkbox"
										checked={valueOf(p) === 'true'}
										onChange={(e) => change(p.key, String(e.target.checked))}
									/>
									<span>{p.label}</span>
								</label>
							),
						)}
				</fieldset>
			</div>
			{restart && <p className="prefs-restart subtle">{t('restartNote')}</p>}
			<div className="dialog-actions">
				<button type="button" className="btn btn-primary" onClick={close}>
					{restart ? t('apply') : t('done')}
				</button>
			</div>
		</DialogFrame>
	)
}
