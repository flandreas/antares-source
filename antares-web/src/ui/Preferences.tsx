import { useSyncExternalStore } from 'react'
import { engine, type ConnectMethod } from '../core/engine'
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
				connect: 'Click a pin, click to add corners, then click the target pin.',
				branch: isTouch ? 'To branch a wire, end a new wire on it.' : `To branch a wire, end a new wire on it, or ${alt}-click the wire to start one there.`,
				status: 'click a pin, then another pin to wire',
				connectKeys: 'Click a pin, then another pin',
				branchKeys: `${alt}-click a wire`,
			}
		: {
				connect: 'Drag from a pin to another pin to connect them.',
				branch: isTouch ? 'To branch a wire, drag from a pin onto it.' : `To branch a wire, drag from a pin onto it, or hold ${alt} and drag from the wire.`,
				status: 'drag from pin to pin to wire',
				connectKeys: 'Drag from pin to pin',
				branchKeys: `${alt} + drag from a wire`,
			}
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
	return (
		<DialogFrame title="Preferences" onCancel={onClose}>
			<div className="dialog-body prefs">
				<fieldset>
					<legend>Drawing wires</legend>
					<label className="radio">
						<input type="radio" name="connect-method" checked={method === 'autoLayout'} onChange={() => setConnectMethod('autoLayout')} />
						<span>
							<strong>Drag from pin to pin</strong>
							<span className="subtle">Wires are routed automatically.{isTouch ? '' : ` Hold ${alt} to place waypoints instead.`}</span>
						</span>
					</label>
					<label className="radio">
						<input type="radio" name="connect-method" checked={method === 'setPoints'} onChange={() => setConnectMethod('setPoints')} />
						<span>
							<strong>Click pins and waypoints</strong>
							<span className="subtle">Click a pin, click to add corners, click the target pin.{isTouch ? '' : ` Hold ${alt} to drag instead.`}</span>
						</span>
					</label>
				</fieldset>
				<fieldset>
					<legend>Appearance</legend>
					<label className="radio">
						<input type="radio" name="theme" checked={theme === 'system'} onChange={() => onThemeChange('system')} />
						<span>
							<strong>System</strong>
							<span className="subtle">Follow your system appearance (currently {systemDark ? 'dark' : 'light'}).</span>
						</span>
					</label>
					<label className="radio">
						<input type="radio" name="theme" checked={theme === 'light'} onChange={() => onThemeChange('light')} />
						<span>
							<strong>Light</strong>
						</span>
					</label>
					<label className="radio">
						<input type="radio" name="theme" checked={theme === 'dark'} onChange={() => onThemeChange('dark')} />
						<span>
							<strong>Dark</strong>
						</span>
					</label>
				</fieldset>
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn btn-primary" onClick={onClose}>
					Done
				</button>
			</div>
		</DialogFrame>
	)
}
