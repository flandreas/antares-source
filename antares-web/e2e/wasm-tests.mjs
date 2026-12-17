// Runs Kotlin/Wasm unit tests in headless Chrome, for the modules whose tests Gradle's Karma runner can't report
// (graph, antares: their output overflows its parser). Unlike Node, Chrome can measure text like the editor.
// Build the test bundles first, e.g.
//   ./gradlew :graph:wasmJsTestTestDevelopmentExecutableCompileSync :antares:wasmJsTestTestDevelopmentExecutableCompileSync
// Usage: pnpm test:wasm [module…] [--filter=text]   (modules default to graph and antares)
import { existsSync, readdirSync, readFileSync } from 'node:fs'
import http from 'node:http'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'
import { findChromium } from './chromium.mjs'

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const args = process.argv.slice(2)
const filter = args.find((a) => a.startsWith('--filter='))?.slice('--filter='.length) ?? ''
const modules = args.filter((a) => !a.startsWith('--'))
if (modules.length === 0) modules.push('graph', 'antares')

// A minimal Mocha-style API for kotlin-test: suites register their tests, which then run one after another
const RUNNER = `<!doctype html><meta charset="utf-8"><script type="module">
const suites = []
let current = { name: '', tests: [], skip: false }
globalThis.kotlinTest = {}
const suite = (skip) => (name, fn) => {
	const parent = current
	current = { name: (parent.name + ' ' + name).trim(), tests: [], skip: skip || parent.skip }
	suites.push(current)
	fn()
	current = parent
}
globalThis.describe = suite(false)
globalThis.xdescribe = suite(true)
globalThis.it = (name, fn) => current.tests.push({ name, fn, skip: current.skip })
globalThis.xit = (name) => current.tests.push({ name, skip: true })
// The tests load translations from a server (TranslationServiceJsImpl); this page serves them instead
const originalFetch = globalThis.fetch
const loading = new Set()
globalThis.fetch = (url, init) => {
	const m = String(url).match(/\\/api\\/translation\\/([^/]+)\\/([^/?]+)/)
	const request = originalFetch(m ? '/translation/' + m[1] + '_' + m[2] + '.properties' : url, init)
	loading.add(request)
	request.finally(() => loading.delete(request))
	return request
}
// Lets pending fetches (translations requested by a test's setup) complete before the next test
const channel = new MessageChannel()
const nextTask = () => new Promise((resolve) => { channel.port1.onmessage = resolve; channel.port2.postMessage(0) })
const settle = async () => { while (loading.size) { await Promise.allSettled([...loading]); await nextTask() } await nextTask() }
const params = new URLSearchParams(location.search)
const filter = params.get('filter') ?? ''
const results = { total: 0, skipped: 0, failures: [] }
try {
	;(await import(params.get('module'))).startUnitTests()
} catch (e) { results.loadError = String(e && (e.stack || e)) }
for (const s of suites) for (const t of s.tests) {
	if (filter && !(s.name + ' ' + t.name).includes(filter)) continue
	if (t.skip) { results.skipped++; continue }
	results.total++
	await settle()
	try { await t.fn() } catch (e) { results.failures.push({ test: s.name + ' › ' + t.name, error: String(e && (e.message || e)) }) }
}
window.results = results
</script>`

// Translation bundles of all modules, by file name (e.g. jabbah-graph_en.properties)
const TRANSLATIONS = new Map(
	readdirSync(ROOT)
		.map((m) => path.join(ROOT, m, 'jvm/rsc'))
		.filter((d) => existsSync(d))
		.flatMap((d) => readdirSync(d).filter((f) => f.endsWith('.properties')).map((f) => [f, path.join(d, f)])),
)

const MIME = { '.mjs': 'text/javascript', '.js': 'text/javascript', '.wasm': 'application/wasm' }

async function run(module, browser) {
	const dir = path.join(ROOT, 'build/jabbah/wasm/packages', `jabbah-${module}-test`, 'kotlin')
	const entry = existsSync(dir) && readdirSync(dir).find((f) => f.endsWith('-test.mjs'))
	if (!entry) throw new Error(`No test bundle in ${dir}; build it with :${module}:wasmJsTestTestDevelopmentExecutableCompileSync`)
	const server = http
		.createServer((req, res) => {
			const file = new URL(req.url, 'http://localhost').pathname
			if (file === '/') return res.writeHead(200, { 'content-type': 'text/html' }).end(RUNNER)
			if (file.startsWith('/translation/')) {
				const bundle = TRANSLATIONS.get(path.basename(file))
				return bundle ? res.writeHead(200, { 'content-type': 'text/plain' }).end(readFileSync(bundle)) : res.writeHead(404).end()
			}
			const local = path.join(dir, path.normalize(file))
			if (!local.startsWith(dir) || !existsSync(local)) return res.writeHead(404).end()
			res.writeHead(200, { 'content-type': MIME[path.extname(local)] ?? 'application/octet-stream' }).end(readFileSync(local))
		})
		.listen(0, '127.0.0.1')
	await new Promise((r) => server.once('listening', r))
	try {
		const page = await browser.newPage()
		const start = Date.now()
		await page.goto(`http://127.0.0.1:${server.address().port}/?module=/${entry}&filter=${encodeURIComponent(filter)}`)
		await page.waitForFunction(() => window.results, null, { timeout: 0, polling: 500 })
		const r = await page.evaluate(() => window.results)
		await page.close()
		if (r.loadError) throw new Error(`${module}: ${r.loadError}`)
		// No test at all means a broken bundle; with a filter, the filter may just not match this module
		if (r.total === 0 && !filter) throw new Error(`${module}: no tests ran`)
		console.log(`${module}: ${r.total} tests, ${r.failures.length} failed, ${r.skipped} skipped (${Date.now() - start} ms)`)
		for (const f of r.failures) console.log(`  ✗ ${f.test}\n    ${f.error.split('\n')[0].slice(0, 300)}`)
		return { failed: r.failures.length, ran: r.total }
	} finally {
		server.close()
	}
}

const browser = await chromium.launch({ headless: true, executablePath: findChromium() })
let failed = 0
let ran = 0
try {
	for (const module of modules) {
		const r = await run(module, browser)
		failed += r.failed
		ran += r.ran
	}
} finally {
	await browser.close()
}
if (ran === 0) console.error(`No tests ran${filter ? ` for --filter=${filter}` : ''}`)
process.exitCode = failed > 0 || ran === 0 ? 1 : 0
