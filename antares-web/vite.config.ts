import { defineConfig, type Plugin } from 'vite'
import react from '@vitejs/plugin-react'
import { fileURLToPath } from 'node:url'
import { cpSync, existsSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync } from 'node:fs'
import { dirname, join } from 'node:path'

// The Kotlin/JS build is a set of UMD modules linked as `jabbah-antares`.
// They must be pre-bundled (CommonJS -> ESM) in dev and transformed in production builds.
// Set ANTARES_KOTLIN_DEV=1 to use the unminified development build of the Kotlin code for debugging.
const kotlinDev = process.env.ANTARES_KOTLIN_DEV === '1'

const version = (JSON.parse(readFileSync(new URL('./package.json', import.meta.url), 'utf8')) as { version: string }).version

const KOTLIN_JS = /dist[\\/]js[\\/].*\.js$/

// The pre-bundled Kotlin library is cached by a hash that ignores the linked library's content; include its build
// time, so the browser doesn't keep using an outdated bundle after the Kotlin code is rebuilt.
const KOTLIN_LIBRARY = fileURLToPath(
	new URL(`../build/antares/dist/js/${kotlinDev ? 'development' : 'production'}Library/jabbah-antares.js`, import.meta.url),
)
const WASM_LIBRARY = fileURLToPath(
	new URL(`../build/antares/dist/wasmJs/${kotlinDev ? 'development' : 'production'}Library/jabbah-antares.wasm`, import.meta.url),
)
const kotlinBuild = (() => {
	try {
		return String(statSync(KOTLIN_LIBRARY).mtimeMs)
	} catch {
		return 'missing'
	}
})()

/**
 * Copies the Kotlin/Wasm engine into `public/wasm`, where dev and production builds serve it. Runs on every build and
 * dev server (re)start, so a Kotlin rebuild reaches the browser.
 */
function wasmEngine(): Plugin {
	return {
		name: 'antares-wasm-engine',
		buildStart() {
			const source = dirname(WASM_LIBRARY)
			const out = fileURLToPath(new URL('./public/wasm', import.meta.url))
			rmSync(out, { recursive: true, force: true })
			if (!existsSync(source)) {
				this.warn(`Kotlin/Wasm library not found at ${source}; the editor falls back to the JS engine`)
				return
			}
			mkdirSync(out, { recursive: true })
			for (const file of readdirSync(source).filter((f) => f.endsWith('.mjs') || f.endsWith('.wasm'))) {
				cpSync(join(source, file), join(out, file))
			}
		},
	}
}

/**
 * Emits the service worker (`sw-template.js`) with the files the editor needs to start offline: all build assets,
 * the Wasm engine, translations and the system library. Sample projects are cached once they were opened.
 */
function serviceWorker(): Plugin {
	return {
		name: 'antares-service-worker',
		apply: 'build',
		generateBundle(_options, bundle) {
			const publicDir = fileURLToPath(new URL('./public', import.meta.url))
			const publicFiles = (dir: string) =>
				existsSync(join(publicDir, dir)) ? readdirSync(join(publicDir, dir)).map((f) => `/${dir}/${f}`) : []
			const precache = [
				'/',
				'/favicon.svg',
				'/data/index.json',
				'/data/system.json',
				...publicFiles('wasm'),
				...publicFiles('data/translations'),
				...Object.keys(bundle)
					.filter((f) => !f.endsWith('.map') && f !== 'index.html')
					.map((f) => `/${f}`),
			]
			const source = readFileSync(fileURLToPath(new URL('./sw-template.js', import.meta.url)), 'utf8')
				.replace('__VERSION__', `${version}-${Date.now().toString(36)}`)
				.replace('__PRECACHE__', JSON.stringify(precache, null, '\t'))
			this.emitFile({ type: 'asset', fileName: 'sw.js', source })
		},
	}
}

/** Restarts the dev server when the Kotlin library is rebuilt, so that it is pre-bundled again. */
function reloadOnKotlinBuild(): Plugin {
	return {
		name: 'antares-reload-on-kotlin-build',
		apply: 'serve',
		configureServer(server) {
			server.watcher.add(KOTLIN_LIBRARY)
			server.watcher.add(WASM_LIBRARY)
			let timer: ReturnType<typeof setTimeout> | undefined
			server.watcher.on('change', (path) => {
				if (path !== KOTLIN_LIBRARY && path !== WASM_LIBRARY) return
				// Gradle writes the files one after another; wait until it's done
				clearTimeout(timer)
				timer = setTimeout(() => void server.restart(), 1500)
			})
		},
	}
}

// Kotlin/JS creates a property reference on every read of a delegated property (`by lazy`, `by logger`) and then
// discards it. Creating one copies the whole KProperty prototype, which costs a large share of simulation and
// drawing time, so these dead statements are removed. Property references that are actually used are kept.
const DEAD_PROPERTY_REF = /^[ \t]*getPropertyCallableRef\((['"])[\w$]*\1, \d, tmp(?:_\d+)?, [\w$]+\([\w$]*\), null\);$/gm

// The pattern depends on the code the Kotlin compiler generates (see "Kotlin/JS workaround" in the README). If a Kotlin update
// changes it, nothing is stripped any more and simulation silently gets slower, so the build fails instead.
let strippedRefs = 0

function stripDeadPropertyRefs(code: string): string {
	if (!code.includes('getPropertyCallableRef')) return code
	return code.replace(DEAD_PROPERTY_REF, () => {
		strippedRefs++
		return ''
	})
}

const NOTHING_STRIPPED =
	'No dead getPropertyCallableRef() statements were stripped from the Kotlin code. ' +
	'The Kotlin compiler output has probably changed; update DEAD_PROPERTY_REF in vite.config.ts.'

function kotlinOptimizations(): Plugin {
	return {
		name: 'antares-kotlin-optimizations',
		enforce: 'pre',
		transform(code, id) {
			return KOTLIN_JS.test(id) ? { code: stripDeadPropertyRefs(code), map: null } : null
		},
		buildEnd(error) {
			if (!error && this.meta.watchMode === false && strippedRefs === 0) this.error(NOTHING_STRIPPED)
		},
	}
}

// Restricts what the page may load and run, so that content from imported projects (e.g. documentation)
// can't run scripts or send data elsewhere even if it got past sanitizing. Only for builds: the dev server
// injects inline scripts. Inline styles are used by React components; AI requests go to OpenRouter;
// image exports fetch data: and blob: URLs.
const CONTENT_SECURITY_POLICY = [
	"default-src 'self'",
	"script-src 'self' 'wasm-unsafe-eval'",
	"style-src 'self' 'unsafe-inline'",
	"img-src 'self' data: blob: https:",
	"font-src 'self' data:",
	"connect-src 'self' data: blob: https://openrouter.ai",
	"worker-src 'self' blob:",
	"object-src 'none'",
	"base-uri 'self'",
	"form-action 'none'",
].join('; ')

function contentSecurityPolicy(): Plugin {
	return {
		name: 'antares-csp',
		apply: 'build',
		transformIndexHtml: () => [
			{ tag: 'meta', attrs: { 'http-equiv': 'Content-Security-Policy', content: CONTENT_SECURITY_POLICY }, injectTo: 'head-prepend' },
		],
	}
}

export default defineConfig({
	plugins: [react(), kotlinOptimizations(), contentSecurityPolicy(), wasmEngine(), serviceWorker(), reloadOnKotlinBuild()],
	define: { __APP_VERSION__: JSON.stringify(version) },
	resolve: kotlinDev
		? {
				alias: {
					'jabbah-antares': fileURLToPath(
						new URL('../build/antares/dist/js/developmentLibrary/jabbah-antares.js', import.meta.url),
					),
				},
			}
		: undefined,
	optimizeDeps: {
		include: ['jabbah-antares'],
		esbuildOptions: {
			define: { __KOTLIN_BUILD__: JSON.stringify(kotlinBuild) },
			plugins: [
				{
					name: 'antares-kotlin-optimizations',
					setup(build) {
						let kotlinLoaded = false
						build.onStart(() => {
							strippedRefs = 0
							kotlinLoaded = false
						})
						build.onLoad({ filter: KOTLIN_JS }, async ({ path }) => {
							kotlinLoaded = true
							return { contents: stripDeadPropertyRefs(readFileSync(path, 'utf8')), loader: 'js' }
						})
						build.onEnd(() => {
							if (kotlinLoaded && strippedRefs === 0) console.warn(NOTHING_STRIPPED)
						})
					},
				},
			],
		},
	},
	worker: {
		format: 'es',
		plugins: () => [kotlinOptimizations()],
	},
	build: {
		commonjsOptions: { include: [/jabbah-antares/, /dist[\\/]js/, /node_modules/] },
		chunkSizeWarningLimit: 8000,
	},
	server: { port: 5317 },
})
