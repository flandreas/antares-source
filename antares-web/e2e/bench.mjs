// Benchmark Antares web editor on Wasm vs JS in Chromium (production build).
// Measures:
//   - Simulated ns per wall second at max speed (speed=100) under CPU-bound load
//     on Ben Eater (10 us clock) and Tanenbaum (Run switch closedOnStart, stock 91 us clock)
//   - Frame times (renderStats: full / partial / scroll) while simulating, panning, and full-repainting
import { existsSync, readdirSync, statSync } from 'node:fs'
import { readFile } from 'node:fs/promises'
import http from 'node:http'
import os from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const DIST = path.join(ROOT, 'dist')
const PORT = Number(process.env.BENCH_PORT || 5332)

const MIME = {
	'.html': 'text/html; charset=utf-8',
	'.js': 'text/javascript; charset=utf-8',
	'.mjs': 'text/javascript; charset=utf-8',
	'.css': 'text/css; charset=utf-8',
	'.wasm': 'application/wasm',
	'.json': 'application/json; charset=utf-8',
	'.xml': 'application/xml; charset=utf-8',
	'.svg': 'image/svg+xml',
	'.png': 'image/png',
	'.properties': 'text/plain; charset=utf-8',
}

function findChromium() {
	if (process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH) return process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH
	const cache = path.join(os.homedir(), 'Library', 'Caches', 'ms-playwright')
	if (existsSync(cache)) {
		for (const d of readdirSync(cache).filter((x) => x.startsWith('chromium-')).sort().reverse()) {
			for (const c of [
				path.join(cache, d, 'chrome-mac-arm64', 'Google Chrome for Testing.app', 'Contents', 'MacOS', 'Google Chrome for Testing'),
				path.join(cache, d, 'chrome-mac', 'Google Chrome for Testing.app', 'Contents', 'MacOS', 'Google Chrome for Testing'),
				path.join(cache, d, 'chrome-linux', 'chrome'),
			]) {
				if (existsSync(c)) return c
			}
		}
	}
	return undefined
}

function startStaticServer(rootDir, port) {
	return new Promise((resolve, reject) => {
		const server = http.createServer(async (req, res) => {
			try {
				const urlPath = new URL(req.url || '/', `http://127.0.0.1:${port}`).pathname
				let filePath = path.join(rootDir, decodeURIComponent(urlPath))
				if (!filePath.startsWith(rootDir)) { res.writeHead(403); res.end(); return }
				if (existsSync(filePath) && statSync(filePath).isDirectory()) filePath = path.join(filePath, 'index.html')
				if (!existsSync(filePath)) { res.writeHead(404); res.end(); return }
				const body = await readFile(filePath)
				res.writeHead(200, { 'Content-Type': MIME[path.extname(filePath).toLowerCase()] || 'application/octet-stream' })
				res.end(body)
			} catch (err) {
				res.writeHead(500)
				res.end(String(err))
			}
		})
		server.on('error', reject)
		server.listen(port, '127.0.0.1', () => resolve(server))
	})
}

function diffStats(a, b) {
	const d = (k) => {
		const frames = (b[k]?.frames || 0) - (a[k]?.frames || 0)
		const ms = (b[k]?.ms || 0) - (a[k]?.ms || 0)
		return { frames, ms, avgMs: frames > 0 ? ms / frames : 0 }
	}
	return { full: d('full'), partial: d('partial'), scroll: d('scroll') }
}

async function getStats(page) {
	return page.evaluate(async () => JSON.parse(await window.engine.api.renderStats()))
}

async function importSampleAndPatch(page, sampleName, patchFn) {
	const heroVisible = await page.locator('.projects-hero').isVisible()
	if (!heroVisible) {
		await page.locator('button.brand[title="All projects"]').click()
		await page.waitForSelector('.projects-hero', { timeout: 10_000 })
	}
	await page.waitForSelector('.sample-list .sample', { timeout: 15_000 })
	await page.locator('.sample-list .sample', { hasText: sampleName }).click()
	await page.waitForSelector('.projects-hero', { state: 'detached', timeout: 30_000 })
	await page.waitForFunction(async () => {
		const s = JSON.parse(await window.engine.api.renderStats())
		return (s?.full?.frames || 0) > 0
	}, { timeout: 15_000 })

	if (patchFn) {
		const exported = await page.evaluate(() => window.engine.exportProject(window.engine.state.project.uuid))
		const patched = patchFn(exported)
		await page.evaluate(async (json) => {
			const uuid = await window.engine.importProject(json)
			await window.engine.openProject(uuid)
		}, patched)
		await page.waitForTimeout(300)
	}
}

async function benchSample(page, sampleName, patchFn) {
	await importSampleAndPatch(page, sampleName, patchFn)
	await page.waitForTimeout(200)

	// 1. CPU-bound simulation benchmark at max speed (100)
	await page.evaluate(async () => {
		await window.engine.api.setSimulating(true)
		await window.engine.api.setSpeed(100)
	})
	await page.waitForSelector('.sim-bar', { timeout: 10_000 })
	await page.waitForTimeout(1000) // warm-up

	const simBefore = await page.evaluate(async () => ({
		t: performance.now(),
		simNs: await window.engine.api.simTimeNanos(),
		stats: JSON.parse(await window.engine.api.renderStats()),
	}))
	await page.waitForTimeout(4000)
	const simAfter = await page.evaluate(async () => ({
		t: performance.now(),
		simNs: await window.engine.api.simTimeNanos(),
		stats: JSON.parse(await window.engine.api.renderStats()),
	}))
	const wallSec = (simAfter.t - simBefore.t) / 1000
	const simNsPerSec = (simAfter.simNs - simBefore.simNs) / wallSec
	const simRender = diffStats(simBefore.stats, simAfter.stats)

	await page.evaluate(() => window.engine.api.setSimulating(false))
	await page.waitForSelector('.sim-bar', { state: 'detached', timeout: 10_000 })
	await page.waitForTimeout(250)

	// 2. Panning benchmark (60 wheel pan steps in Edit mode)
	const canvas = page.locator('canvas[aria-label="Circuit editor"]')
	const box = await canvas.boundingBox()
	await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2)
	await page.mouse.wheel(12, 8)
	await page.waitForTimeout(100)

	const panBefore = await getStats(page)
	for (let i = 0; i < 60; i++) {
		const dir = i < 30 ? 1 : -1
		await page.mouse.wheel(15 * dir, 10 * dir)
		await page.waitForTimeout(20)
	}
	await page.waitForTimeout(150)
	const panAfter = await getStats(page)
	const panRender = diffStats(panBefore, panAfter)

	// 3. Full repaint benchmark (20 zoom steps)
	const zoomBefore = await getStats(page)
	for (let i = 0; i < 20; i++) {
		await page.evaluate((inOut) => (inOut ? window.engine.api.zoomIn() : window.engine.api.zoomOut()), i % 2 === 0)
		await page.waitForTimeout(40)
	}
	await page.waitForTimeout(150)
	const zoomAfter = await getStats(page)
	const zoomRender = diffStats(zoomBefore, zoomAfter)

	return {
		sample: sampleName,
		simNsPerSec,
		simWallSec: wallSec,
		simRender,
		panRender,
		zoomRender,
	}
}

function patchBenEaterFastClock(exportedJson) {
	// Set Ben Eater's Clock subcircuit period from 500 ms (2 Hz) to 10 us (100 kHz) so max speed is CPU-bound.
	if (!exportedJson.includes("delay='500000000'")) {
		throw new Error('Could not find Ben Eater clock delay in exported project')
	}
	return exportedJson.replace("delay='500000000'", "delay='10000'")
}

function patchTanenbaumAutoRun(exportedJson) {
	// Close Tanenbaum's Run switch at startup so the microcomputer executes its microprogram at stock 91 us clock.
	const target = "name='Run'/>"
	if (!exportedJson.includes(target)) {
		throw new Error('Could not find Tanenbaum Run switch in exported project')
	}
	return exportedJson.replace(target, "name='Run' closedOnStart='true'/>")
}

async function benchEngine(browser, engineMode) {
	const context = await browser.newContext({ viewport: { width: 1440, height: 900 } })
	const page = await context.newPage()
	const url =
		engineMode === 'wasm'
			? `http://127.0.0.1:${PORT}/?debug=1`
			: `http://127.0.0.1:${PORT}/?engine=js&debug=1`
	const t0 = performance.now()
	await page.goto(url, { waitUntil: 'domcontentloaded' })
	await page.waitForSelector('.projects-hero', { timeout: 30_000 })
	const bootMs = performance.now() - t0
	const activeEngine = await page.evaluate(() => document.documentElement.dataset.engine)
	if (activeEngine !== engineMode) throw new Error(`Expected ${engineMode}, got ${activeEngine}`)

	const ben = await benchSample(page, 'Ben Eater 8-bit computer', patchBenEaterFastClock)
	const tan = await benchSample(page, 'Microcomputer (Tanenbaum)', patchTanenbaumAutoRun)
	await context.close()
	return { engine: engineMode, bootMs, ben, tan }
}

function fmt(n, digits = 2) {
	return Number.isFinite(n) ? n.toFixed(digits) : 'n/a'
}

async function main() {
	const server = await startStaticServer(DIST, PORT)
	const browser = await chromium.launch({ headless: true, executablePath: findChromium() })
	try {
		const wasm = await benchEngine(browser, 'wasm')
		const js = await benchEngine(browser, 'js')

		console.log('\n=== SUMMARY ===')
		console.log(`Cold boot: Wasm ${fmt(wasm.bootMs, 0)} ms vs JS ${fmt(js.bootMs, 0)} ms (${fmt(js.bootMs / wasm.bootMs)}x)`)
		for (const key of ['ben', 'tan']) {
			const w = wasm[key]
			const j = js[key]
			console.log(`\n-- ${w.sample} --`)
			console.log(`  Sim speed (max): Wasm ${Math.round(w.simNsPerSec).toLocaleString()} ns/s vs JS ${Math.round(j.simNsPerSec).toLocaleString()} ns/s -> ${fmt(w.simNsPerSec / j.simNsPerSec)}x`)
			console.log(`  Sim partial:     Wasm ${w.simRender.partial.frames}f avg ${fmt(w.simRender.partial.avgMs)} ms | JS ${j.simRender.partial.frames}f avg ${fmt(j.simRender.partial.avgMs)} ms`)
			console.log(`  Sim full:        Wasm ${w.simRender.full.frames}f avg ${fmt(w.simRender.full.avgMs)} ms | JS ${j.simRender.full.frames}f avg ${fmt(j.simRender.full.avgMs)} ms`)
			console.log(`  Pan scroll:      Wasm ${w.panRender.scroll.frames}f avg ${fmt(w.panRender.scroll.avgMs)} ms | JS ${j.panRender.scroll.frames}f avg ${fmt(j.panRender.scroll.avgMs)} ms`)
			console.log(`  Zoom full:       Wasm ${w.zoomRender.full.frames}f avg ${fmt(w.zoomRender.full.avgMs)} ms | JS ${j.zoomRender.full.frames}f avg ${fmt(j.zoomRender.full.avgMs)} ms`)
		}
	} finally {
		await browser.close()
		server.close()
	}
}

main().catch((err) => {
	console.error(err)
	process.exit(1)
})
