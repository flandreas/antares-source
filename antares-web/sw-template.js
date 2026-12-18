// Service worker of the production build, which lets the editor start offline and fast. The build (vite.config.ts,
// `serviceWorker`) replaces the placeholders with its version and the files to precache.
// Each version's cache holds one consistent set of files (page, bundles, Wasm engine, translations, data), filled
// when the worker installs, and the page and its files are answered from that set first. A new version is installed
// in the background and takes over once no tab of the old one is left, or when the only open tab asks for it (see
// src/core/updates.ts), so open tabs never mix versions.
// Hashed files that aren't precached (the Kotlin/JS engine, which only browsers without Wasm GC load) are added to
// the set when first loaded. Sample projects are cached separately once opened, so they open offline too.

const VERSION = '__VERSION__'
const PRECACHE = __PRECACHE__
const CACHE = `antares-${VERSION}`
const SAMPLES = 'antares-samples'
const PRECACHED = new Set(PRECACHE)
// Requests for scripts carry an Origin header, the precache requests don't; servers that answer with `Vary: Origin`
// would otherwise make every lookup miss
const MATCH = { ignoreVary: true, ignoreSearch: true }

// Files with the build's hash in their path never change, so the copies the page just loaded are taken from the HTTP
// cache (instead of downloading the Wasm engine again). The others are revalidated: the HTTP cache may still hold the
// previous version's page, pointing at that version's bundles.
const HASHED = /^\/(assets|wasm)\//

self.addEventListener('install', (event) => {
	const request = (path) => new Request(path, { cache: HASHED.test(path) ? 'force-cache' : 'no-cache' })
	event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(PRECACHE.map(request))))
})

// A tab asks to switch to this (waiting) version: allowed only while it is the only tab of the editor, so that no
// other tab ends up loading files of a version it didn't start with. Answers on the given port whether it switches.
self.addEventListener('message', (event) => {
	if (event.data !== 'activateIfAlone') return
	event.waitUntil(
		self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((tabs) => {
			const alone = tabs.length <= 1
			event.ports[0]?.postMessage(alone)
			if (alone) return self.skipWaiting()
		}),
	)
})

self.addEventListener('activate', (event) => {
	event.waitUntil(
		caches
			.keys()
			.then((keys) => Promise.all(keys.filter((k) => k.startsWith('antares-') && k !== CACHE && k !== SAMPLES).map((k) => caches.delete(k))))
			.then(() => self.clients.claim()),
	)
})

self.addEventListener('fetch', (event) => {
	const request = event.request
	const url = new URL(request.url)
	if (request.method !== 'GET' || url.origin !== self.location.origin) return
	if (request.mode === 'navigate') {
		event.respondWith(fromCache('/').then((cached) => cached ?? fetch(request)))
	} else if (PRECACHED.has(url.pathname)) {
		event.respondWith(fromCache(url.pathname).then((cached) => cached ?? fetch(request)))
	} else if (url.pathname.startsWith('/assets/') || url.pathname.startsWith('/wasm/')) {
		// Hashed files never change
		event.respondWith(fromCache(url.pathname).then((cached) => cached ?? fetchAndKeep(event, CACHE, request)))
	} else if (url.pathname.startsWith('/data/samples/')) {
		event.respondWith(fetchSample(event, request))
	}
})

/** [path] from this version's files. */
const fromCache = (path) => caches.open(CACHE).then((cache) => cache.match(path, MATCH))

/** Fetches [request] and keeps a copy in cache [name] in the background; a full cache doesn't fail the request. */
async function fetchAndKeep(event, name, request) {
	const response = await fetch(request)
	if (response.ok) {
		const copy = response.clone()
		event.waitUntil(
			caches
				.open(name)
				.then((cache) => cache.put(request, copy))
				.catch(() => {}),
		)
	}
	return response
}

/** Fetches a sample file, keeping it for offline use, or answers from that copy when offline. */
async function fetchSample(event, request) {
	try {
		return await fetchAndKeep(event, SAMPLES, request)
	} catch {
		const cached = await caches.open(SAMPLES).then((cache) => cache.match(request, MATCH))
		return cached ?? Response.error()
	}
}
