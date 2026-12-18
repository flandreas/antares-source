import { defineConfig, type Plugin } from 'vite'
import react from '@vitejs/plugin-react'
import { fileURLToPath } from 'node:url'
import { createHash } from 'node:crypto'
import { cpSync, existsSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { promisify } from 'node:util'
import { brotliCompress, constants as zlibConstants, gzip } from 'node:zlib'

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

/** The files of the Kotlin/Wasm engine that the worker loads (see engineHost.ts `loadWasmBackend`). */
const WASM_FILES = ['jabbah-antares.wasm', 'jabbah-antares.import-object.mjs', 'jabbah-antares.js-builtins.mjs']

/**
 * The Kotlin/Wasm engine is served from `wasm/<hash of its files>/`, so its files can be cached for good and a
 * browser never combines glue code and Wasm binary of different builds.
 */
const wasmDir = (() => {
	const source = dirname(WASM_LIBRARY)
	if (!WASM_FILES.every((f) => existsSync(join(source, f)))) return 'wasm/missing/'
	const hash = createHash('sha256')
	for (const f of WASM_FILES) hash.update(readFileSync(join(source, f)))
	return `wasm/${hash.digest('hex').slice(0, 12)}/`
})()

/**
 * Copies the Kotlin/Wasm engine into `public/wasm/<hash>`, where dev and production builds serve it. Runs on every
 * build and dev server (re)start, so a Kotlin rebuild reaches the browser.
 */
function wasmEngine(): Plugin {
	return {
		name: 'antares-wasm-engine',
		buildStart() {
			const source = dirname(WASM_LIBRARY)
			rmSync(fileURLToPath(new URL('./public/wasm', import.meta.url)), { recursive: true, force: true })
			if (wasmDir.endsWith('missing/')) {
				this.warn(`Kotlin/Wasm library not found at ${source}; the editor falls back to the JS engine`)
				return
			}
			const out = fileURLToPath(new URL(`./public/${wasmDir}`, import.meta.url))
			mkdirSync(out, { recursive: true })
			for (const file of WASM_FILES) cpSync(join(source, file), join(out, file))
		},
	}
}

/**
 * Emits the service worker (`sw-template.js`) with the files the editor needs to start offline: all build assets,
 * the Wasm engine, translations and the system library. The Kotlin/JS engine is only needed by browsers without
 * Wasm GC, so it is cached when it is first loaded rather than up front; sample projects once they were opened.
 */
function serviceWorker(): Plugin {
	return {
		name: 'antares-service-worker',
		apply: 'build',
		generateBundle(_options, bundle) {
			const publicDir = fileURLToPath(new URL('./public', import.meta.url))
			const publicFiles = (dir: string) =>
				existsSync(join(publicDir, dir)) ? readdirSync(join(publicDir, dir)).map((f) => `/${dir}${f}`) : []
			const precache = [
				'/',
				'/favicon.svg',
				'/data/index.json',
				'/data/system.json',
				'/data/translations-en.json',
				'/data/translations-de.json',
				...publicFiles(wasmDir),
				// The JS engine is emitted as an asset of the worker build
				...Object.keys(bundle)
					.filter((f) => !f.endsWith('.map') && f !== 'index.html' && !/^assets\/jsBackend-/.test(f))
					.map((f) => `/${f}`),
			]
			const source = readFileSync(fileURLToPath(new URL('./sw-template.js', import.meta.url)), 'utf8')
				.replace('__VERSION__', `${version}-${Date.now().toString(36)}`)
				.replace('__PRECACHE__', JSON.stringify(precache, null, '\t'))
			this.emitFile({ type: 'asset', fileName: 'sw.js', source })
		},
	}
}

/** Types of files that are worth compressing */
const COMPRESSIBLE = /\.(js|mjs|css|html|json|wasm|svg|xml|cir|properties)$/

/**
 * Writes Brotli (`.br`) and gzip (`.gz`) versions of the build's files next to them, for hosts that serve
 * precompressed files (see "Hosting" in the README). Brotli makes the Wasm engine about 25 % smaller than gzip.
 */
function precompress(): Plugin {
	let outDir = ''
	return {
		name: 'antares-precompress',
		apply: 'build',
		configResolved(config) {
			outDir = config.build.outDir
		},
		async closeBundle() {
			const files = (dir: string): string[] =>
				readdirSync(dir, { withFileTypes: true }).flatMap((e) => (e.isDirectory() ? files(join(dir, e.name)) : [join(dir, e.name)]))
			const brotli = promisify(brotliCompress)
			const gz = promisify(gzip)
			await Promise.all(
				files(outDir)
					.filter((f) => COMPRESSIBLE.test(f) && statSync(f).size >= 1024)
					.map(async (f) => {
						const data = readFileSync(f)
						const [br, gzipped] = await Promise.all([
							brotli(data, { params: { [zlibConstants.BROTLI_PARAM_QUALITY]: 11, [zlibConstants.BROTLI_PARAM_SIZE_HINT]: data.length } }),
							gz(data, { level: 9 }),
						])
						writeFileSync(`${f}.br`, br)
						writeFileSync(`${f}.gz`, gzipped)
					}),
			)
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
	plugins: [
		react(),
		kotlinOptimizations(),
		contentSecurityPolicy(),
		wasmEngine(),
		serviceWorker(),
		precompress(),
		reloadOnKotlinBuild(),
	],
	define: { __APP_VERSION__: JSON.stringify(version), __WASM_DIR__: JSON.stringify(wasmDir) },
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
