// Service worker of the production build, which lets the editor start offline. The build (vite.config.ts,
// `serviceWorker`) replaces the placeholders with its version and the files to precache.
// Hashed build assets never change, so they are served from the cache. Everything else (the page, the Wasm engine,
// translations, samples) is fetched from the network as before and only falls back to the cache when offline.

const VERSION = '__VERSION__'
const PRECACHE = __PRECACHE__
const CACHE = `antares-${VERSION}`

self.addEventListener('install', (event) => {
	event.waitUntil(
		caches
			.open(CACHE)
			.then((cache) => cache.addAll(PRECACHE))
			.then(() => self.skipWaiting()),
	)
})

self.addEventListener('activate', (event) => {
	event.waitUntil(
		caches
			.keys()
			.then((keys) => Promise.all(keys.filter((k) => k.startsWith('antares-') && k !== CACHE).map((k) => caches.delete(k))))
			.then(() => self.clients.claim()),
	)
})

self.addEventListener('fetch', (event) => {
	const request = event.request
	const url = new URL(request.url)
	if (request.method !== 'GET' || url.origin !== self.location.origin) return
	if (url.pathname.startsWith('/assets/')) {
		event.respondWith(caches.match(request).then((cached) => cached ?? fetchAndCache(request)))
	} else {
		event.respondWith(
			fetchAndCache(request).catch(() =>
				caches.match(request, { ignoreSearch: request.mode === 'navigate' }).then(
					(cached) => cached ?? (request.mode === 'navigate' ? caches.match('/') : Response.error()),
				),
			),
		)
	}
})

/** Fetches [request] and keeps a successful response for offline use. */
async function fetchAndCache(request) {
	const response = await fetch(request)
	if (response.ok) {
		const copy = response.clone()
		void caches.open(CACHE).then((cache) => cache.put(request, copy))
	}
	return response
}
