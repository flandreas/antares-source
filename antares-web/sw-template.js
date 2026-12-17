// Service worker of the production build, which lets the editor start offline. The build (vite.config.ts,
// `serviceWorker`) replaces the placeholders with its version and the files to precache.
// Each version's cache holds one consistent set of files (page, bundles, Wasm engine, translations), filled when the
// worker installs. Online, requests go to the network as before; offline, they are answered from that set. A new
// version takes over only once no tab of the old one is left, so open tabs never lose their files.
// Sample projects are cached separately once opened, so they open offline too.

const VERSION = '__VERSION__'
const PRECACHE = __PRECACHE__
const CACHE = `antares-${VERSION}`
const SAMPLES = 'antares-samples'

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
	if (url.pathname.startsWith('/assets/')) {
		// Hashed files never change
		event.respondWith(fromCache(request).then((cached) => cached ?? fetch(request)))
	} else if (url.pathname.startsWith('/data/samples/')) {
		event.respondWith(fetchSample(request))
	} else {
		event.respondWith(
			fetch(request).catch(() =>
				fromCache(request.mode === 'navigate' ? '/' : request).then((cached) => cached ?? Response.error()),
			),
		)
	}
})

/** [request] from this version's files. */
const fromCache = (request) => caches.open(CACHE).then((cache) => cache.match(request))

/** Fetches a sample file, keeping it for offline use, or answers from that copy when offline. */
async function fetchSample(request) {
	const cache = await caches.open(SAMPLES)
	try {
		const response = await fetch(request)
		if (response.ok) await cache.put(request, response.clone())
		return response
	} catch {
		return (await cache.match(request)) ?? Response.error()
	}
}
