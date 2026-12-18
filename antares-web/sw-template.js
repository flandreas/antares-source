// Service worker of the production build, which lets the editor start offline and fast. The build (vite.config.ts,
// `serviceWorker`) replaces the placeholders with its version and the files to precache.
// Each version's cache holds one consistent set of files (page, bundles, Wasm engine, translations, data), filled
// when the worker installs, and the page and its files are answered from that set first. A new version is installed
// in the background and takes over only once no tab of the old one is left, so open tabs never mix versions.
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

self.addEventListener('install', (event) => {
	event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(PRECACHE)))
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
