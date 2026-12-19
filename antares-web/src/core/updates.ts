// Brings new versions of the editor to the user. The service worker (sw-template.js) installs a new version in the
// background and keeps serving the old one while any tab uses it, so that no tab mixes files of two versions:
// - When this is the only tab, a waiting version is switched to on start, before the editor starts, so that reloading
//   updates.
// - Otherwise, or when a version arrives while the editor is open, the user is offered to reload (`update.state`).
// - Without a service worker, a deploy removes the files of the running version: when loading one of them fails,
//   the user is asked to reload too.
import { engine } from './engine'
import { t } from '../i18n/en/core'

export type UpdateState = 'none' | 'available' | 'reloadNeeded'

type Listener = () => void

/** How often a tab that stays open looks for a new version, when it becomes visible. */
const CHECK_INTERVAL = 30 * 60_000

class Updates {
	state: UpdateState = 'none'
	private readonly listeners = new Set<Listener>()
	private registration: ServiceWorkerRegistration | null = null
	private switching = false
	private registering = false

	/**
	 * Resolves when this tab stays with the version it loaded, so the editor can start; never if it switches to a
	 * waiting version instead (and reloads).
	 */
	settled: Promise<void> = Promise.resolve()

	subscribe = (listener: Listener): (() => void) => {
		this.listeners.add(listener)
		return () => this.listeners.delete(listener)
	}

	private set(state: UpdateState) {
		if (this.state === state || this.state === 'reloadNeeded') return
		this.state = state
		this.listeners.forEach((l) => l())
	}

	/**
	 * Prepares for the service worker, which lets the editor start offline and fast, and for versions it brings.
	 * Call [registerWorker] once the editor started.
	 */
	register() {
		window.addEventListener('vite:preloadError', () => this.loadFailed())
		if (!import.meta.env.PROD || !('serviceWorker' in navigator)) return
		// A new version taking over a page of the old one (also after this tab stopped waiting for its answer to
		// switch) serves only its own files, so the page reloads; the first worker taking control on the first visit
		// changes nothing
		const controlled = !!navigator.serviceWorker.controller
		navigator.serviceWorker.addEventListener('controllerchange', () => {
			if (this.switching || controlled) void reload()
		})
		this.settled = this.switchOnStart()
	}

	/**
	 * Registers the service worker. Called once the editor started (or couldn't), as the first install stores all of
	 * the app's files, which would otherwise compete with starting it on slow connections.
	 */
	registerWorker() {
		if (!import.meta.env.PROD || !('serviceWorker' in navigator) || this.registering) return
		this.registering = true
		const register = () =>
			navigator.serviceWorker.register('/sw.js').then(
				// Undefined where service workers are blocked (e.g. in some test browsers)
				(registration: ServiceWorkerRegistration | undefined) => registration && this.watch(registration),
				(e: unknown) => console.warn('Offline support is unavailable:', e),
			)
		if (document.readyState === 'complete') void register()
		else window.addEventListener('load', () => void register(), { once: true })
	}

	/** Switches to a version that arrived while the old one was in use, if this tab is the only one. */
	private async switchOnStart(): Promise<void> {
		if (!navigator.serviceWorker.controller) return
		const waiting = (await navigator.serviceWorker.getRegistration().catch(() => undefined))?.waiting
		if (!waiting) return
		// Chrome doesn't switch while the old version still serves files of the loading page
		if (document.readyState !== 'complete') await new Promise((loaded) => addEventListener('load', loaded, { once: true }))
		if (await this.activate(waiting, false, 1000)) return new Promise(() => {})
	}

	private watch(registration: ServiceWorkerRegistration) {
		this.registration = registration
		// Without a controller, a new worker is the first version: nothing to update
		const offer = () => {
			if (registration.waiting && navigator.serviceWorker.controller) this.set('available')
		}
		const follow = (worker: ServiceWorker | null) => worker?.addEventListener('statechange', () => worker.state === 'installed' && offer())
		offer()
		// A version may be installing already: the browser looks for one when the page loads, before this runs
		follow(registration.installing)
		registration.addEventListener('updatefound', () => follow(registration.installing))
		// Looks for a new version now too, rather than relying on the browser doing so on load
		void registration.update().catch(() => {})
		let lastCheck = Date.now()
		document.addEventListener('visibilitychange', () => {
			if (document.visibilityState !== 'visible' || Date.now() - lastCheck < CHECK_INTERVAL) return
			lastCheck = Date.now()
			void registration.update().catch(() => {})
		})
	}

	/**
	 * Switches to the waiting version [worker] if this is the only tab of the editor, which then reloads; resolves
	 * whether it does. Otherwise offers the update; [ask] tells the user why it can't be done now.
	 */
	private async activate(worker: ServiceWorker, ask: boolean, timeout = 3000): Promise<boolean> {
		const channel = new MessageChannel()
		const alone = new Promise<boolean>((resolve) => {
			channel.port1.onmessage = (e: MessageEvent<boolean>) => resolve(e.data)
			setTimeout(() => resolve(false), timeout)
		})
		this.switching = true
		worker.postMessage('activateIfAlone', [channel.port2])
		if (await alone) return true
		this.switching = false
		this.set('available')
		if (ask) engine.message('info', '', t('closeOtherTabs'))
		return false
	}

	/** Reloads into the new version, after saving. */
	async apply(): Promise<void> {
		const waiting = this.registration?.waiting
		if (this.state === 'available' && waiting) await this.activate(waiting, true)
		else await reload()
	}

	/** A file of this version couldn't be loaded, presumably because a new version replaced it on the server. */
	loadFailed() {
		this.set('reloadNeeded')
	}
}

/** Saves, then reloads the page. */
async function reload() {
	if (engine.started && engine.tabLock.held) await engine.flush()
	location.reload()
}

export const updates = new Updates()
