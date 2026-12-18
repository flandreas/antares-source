// Lets only one tab edit the projects stored in this browser. Otherwise two tabs would overwrite each other's
// changes, because each keeps its own copy of the files in memory.
// The editing tab holds a Web Lock. Another tab can take over: the editing tab saves, stops persisting and
// releases the lock.

const LOCK = 'antares-web-editor'
const CHANNEL = 'antares-web-tabs'
/** Set in the session storage of a tab that is left while editing, which survives reloading it. */
const EDITING = 'antares.editingTab'
/** How long to wait for the editing tab to hand over before taking the lock anyway, e.g. if it hangs. */
const HANDOVER_TIMEOUT = 3000
/** How long a waiting tab that got the lock leaves it to the editing tab, in case that one is just reloading. */
const RECLAIM_TIME = 1500

export class TabLock {
	private channel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(CHANNEL)
	private release: (() => void) | null = null

	/** Called in the editing tab when another tab takes over; must save and stop persisting before resolving. */
	onTakeover: () => Promise<void> = () => Promise.resolve()
	/** Called after this tab lost the lock. */
	onLost: () => void = () => {}
	/**
	 * Called when another tab took the lock without this tab handing it over (it didn't answer in time); must stop
	 * persisting at once, since the other tab is already editing.
	 */
	onRevoked: () => void = () => {}

	constructor() {
		if (this.channel) this.channel.onmessage = (e) => {
			if (e.data === 'takeover' && this.release) void this.handOver()
		}
		addEventListener('pagehide', () => storeEditing(this.release !== null))
	}

	/** Whether this tab holds the lock (and may edit). */
	get held(): boolean {
		return this.release !== null || !navigator.locks
	}

	/**
	 * Takes the lock if no other tab holds it. Browsers without Web Locks always get it. A reloaded editing tab takes
	 * it back from a tab that got it while this one reloaded.
	 */
	async tryAcquire(): Promise<boolean> {
		if (await this.request({ ifAvailable: true })) return true
		if (!reloadedWhileEditing()) return false
		await this.takeOver()
		return true
	}

	/**
	 * Takes the lock as soon as the editing tab releases it, e.g. when it is closed. Resolves whether it was taken,
	 * false if [signal] aborted the wait first, or if the editing tab only reloaded and took it back.
	 */
	async acquireWhenFree(signal: AbortSignal): Promise<boolean> {
		if (!(await this.request({ signal }))) return false
		await new Promise((resolve) => setTimeout(resolve, RECLAIM_TIME))
		return this.held
	}

	/** Asks the editing tab to hand over, then takes the lock. */
	async takeOver(): Promise<void> {
		this.channel?.postMessage('takeover')
		// The waiting request is cancelled before stealing, or it would take the lock again whenever it's released
		const waiting = new AbortController()
		const handedOver = this.request({ signal: waiting.signal })
		const timeout = new Promise<false>((resolve) => setTimeout(() => resolve(false), HANDOVER_TIMEOUT))
		if (!(await Promise.race([handedOver, timeout]))) {
			waiting.abort()
			await this.request({ steal: true })
		}
	}

	private request(options: LockOptions): Promise<boolean> {
		if (!navigator.locks) return Promise.resolve(true)
		return new Promise((resolve) => {
			let granted = false
			navigator.locks
				.request(LOCK, options, (lock) => {
					if (!lock) return resolve(false)
					granted = true
					resolve(true)
					// Hold the lock until released
					return new Promise<void>((r) => (this.release = r))
				})
				.catch(() => {
					// Another tab stole the lock this tab held (aborting the signal afterwards changes nothing)
					if (granted) this.lost(true)
					// Otherwise this tab cancelled the request before it got the lock
					else resolve(false)
				})
		})
	}

	private async handOver() {
		try {
			await this.onTakeover()
		} finally {
			this.release?.()
			this.lost(false)
		}
	}

	private lost(revoked: boolean) {
		if (!this.release) return
		this.release = null
		if (revoked) this.onRevoked()
		this.onLost()
	}
}

function storeEditing(editing: boolean) {
	try {
		if (editing) sessionStorage.setItem(EDITING, '1')
		else sessionStorage.removeItem(EDITING)
	} catch {
		// Storage unavailable
	}
}

/** Whether this page is a reload of the tab that was editing. */
function reloadedWhileEditing(): boolean {
	try {
		const navigation = performance.getEntriesByType('navigation')[0] as PerformanceNavigationTiming | undefined
		return navigation?.type === 'reload' && sessionStorage.getItem(EDITING) === '1'
	} catch {
		return false
	}
}
