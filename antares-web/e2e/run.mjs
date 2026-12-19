// End-to-end browser verification for Antares web editor on both Wasm and JS engines.
// Usage: pnpm e2e           (runs both default Wasm and ?engine=js)
//        pnpm e2e wasm      (runs default Wasm only)
//        pnpm e2e js        (runs ?engine=js only)
import { existsSync, statSync } from 'node:fs'
import { readFile } from 'node:fs/promises'
import http from 'node:http'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'
import { findChromium } from './chromium.mjs'

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const DIST = path.join(ROOT, 'dist')
const PORT = Number(process.env.E2E_PORT || 5331)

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
	'.jpg': 'image/jpeg',
	'.ico': 'image/x-icon',
	'.properties': 'text/plain; charset=utf-8',
	'.txt': 'text/plain; charset=utf-8',
	'.woff2': 'font/woff2',
}


function startStaticServer(rootDir, port) {
	return new Promise((resolve, reject) => {
		const server = http.createServer(async (req, res) => {
			try {
				const urlPath = new URL(req.url || '/', `http://127.0.0.1:${port}`).pathname
				let filePath = path.join(rootDir, decodeURIComponent(urlPath))
				if (!filePath.startsWith(rootDir)) {
					res.writeHead(403)
					res.end('Forbidden')
					return
				}
				if (existsSync(filePath) && statSync(filePath).isDirectory()) {
					filePath = path.join(filePath, 'index.html')
				}
				if (!existsSync(filePath)) {
					res.writeHead(404)
					res.end('Not found')
					return
				}
				const ext = path.extname(filePath).toLowerCase()
				const body = await readFile(filePath)
				res.writeHead(200, { 'Content-Type': MIME[ext] || 'application/octet-stream' })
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

function assert(cond, msg) {
	if (!cond) throw new Error(`Assertion failed: ${msg}`)
}

async function runSuite(browser, engineMode) {
	const label = engineMode === 'wasm' ? 'wasm (default)' : 'js (?engine=js)'
	console.log(`\n=== E2E: ${label} ===`)
	const context = await browser.newContext({
		viewport: { width: 1440, height: 900 },
		acceptDownloads: true,
	})
	const page = await context.newPage()
	const errors = []
	page.on('console', (msg) => {
		if (msg.type() === 'error') errors.push(`console.error: ${msg.text()}`)
	})
	page.on('pageerror', (err) => {
		errors.push(`pageerror: ${err.message || err}`)
	})

	const url =
		engineMode === 'wasm'
			? `http://127.0.0.1:${PORT}/?debug=1`
			: `http://127.0.0.1:${PORT}/?engine=js&debug=1`

	try {
		// 1. Open app & verify engine backend
		await page.goto(url, { waitUntil: 'domcontentloaded' })
		await page.waitForSelector('.projects-hero', { timeout: 30_000 })
		const activeEngine = await page.evaluate(() => document.documentElement.dataset.engine)
		assert(activeEngine === engineMode, `expected engine='${engineMode}', got '${activeEngine}'`)
		console.log(`  [ok] App booted on engine=${activeEngine}`)

		// Wait for examples list
		await page.waitForSelector('.sample-list .sample', { timeout: 15_000 })

		// 2. Import "Ben Eater 8-bit computer" sample and run simulation
		await page.locator('.sample-list .sample', { hasText: 'Ben Eater 8-bit computer' }).click()
		await page.waitForSelector('.projects-hero', { state: 'detached', timeout: 30_000 })
		const circuitCanvas = page.locator('canvas[aria-label="Circuit editor"]')
		await circuitCanvas.waitFor({ state: 'visible', timeout: 15_000 })
		await page.waitForFunction(async () => {
			const e = window.engine
			if (!e) return false
			const s = JSON.parse(await e.api.renderStats())
			return ((s?.full?.frames || 0) + (s?.partial?.frames || 0)) > 0
		}, { timeout: 15_000 })
		console.log('  [ok] Imported Ben Eater 8-bit computer and rendered canvas')

		// Start simulation on Ben Eater
		await page.locator('button[role="tab"]', { hasText: 'Simulate' }).click()
		await page.waitForSelector('.sim-bar', { timeout: 10_000 })
		await page.waitForTimeout(500)
		const benSimTime = await page.evaluate(() => window.engine.api.simTimeNanos())
		assert(benSimTime > 0, `Ben Eater simulation time did not advance (${benSimTime})`)
		assert((await page.locator('.toast-error').count()) === 0, 'Starting the simulation showed an error toast')
		console.log(`  [ok] Simulated Ben Eater (simTime=${Math.round(benSimTime)} ns)`)
		await page.locator('button[role="tab"]', { hasText: 'Edit' }).click()
		await page.waitForSelector('.sim-bar', { state: 'detached', timeout: 10_000 })

		// 3. Import "Microcomputer (Tanenbaum)" sample and run simulation
		await page.locator('button.brand[title="All projects"]').click()
		await page.waitForSelector('.projects-hero', { timeout: 10_000 })
		await page.locator('.sample-list .sample', { hasText: 'Microcomputer (Tanenbaum)' }).click()
		await page.waitForSelector('.projects-hero', { state: 'detached', timeout: 30_000 })
		await page.waitForFunction(() => window.engine?.state?.project?.name?.includes('Tanenbaum'), { timeout: 15_000 })
		await page.locator('button[role="tab"]', { hasText: 'Simulate' }).click()
		await page.waitForSelector('.sim-bar', { timeout: 10_000 })
		await page.waitForTimeout(500)
		const tanSimTime = await page.evaluate(() => window.engine.api.simTimeNanos())
		assert(tanSimTime > 0, `Tanenbaum simulation time did not advance (${tanSimTime})`)
		console.log(`  [ok] Imported & simulated Microcomputer (Tanenbaum) (simTime=${Math.round(tanSimTime)} ns)`)
		await page.locator('button[role="tab"]', { hasText: 'Edit' }).click()
		await page.waitForSelector('.sim-bar', { state: 'detached', timeout: 10_000 })

		// 4. Create new project, edit: place components from palette, wire, undo/redo, simulate & click switch
		await page.locator('button.brand[title="All projects"]').click()
		await page.waitForSelector('.projects-hero', { timeout: 10_000 })
		await page.locator('.projects-actions button', { hasText: 'New project' }).click()
		await page.locator('button[type="submit"]', { hasText: 'Create project' }).click()
		await page.waitForSelector('.projects-hero', { state: 'detached', timeout: 15_000 })
		await page.waitForFunction(() => window.engine?.state?.circuit != null, { timeout: 10_000 })

		// Capture default circuit name so we can return to it later
		const circuitName = await page.evaluate(() => window.engine.state.circuit.name)

		// Search palette for a switch/input and place it via click
		const searchInput = page.locator('input[aria-label="Search components"]')
		await searchInput.fill('Input')
		const inputItem = page.locator('.palette-item').first()
		await inputItem.waitFor({ state: 'visible', timeout: 10_000 })
		await inputItem.click()
		await page.waitForFunction(() => window.engine.state.componentCount >= 1, { timeout: 10_000 })
		const box = await circuitCanvas.boundingBox()
		assert(box && box.width > 200 && box.height > 200, 'canvas has valid bounding box')
		const cx = box.x + box.width / 2
		const cy = box.y + box.height / 2

		// Drag the placed Input body (cx + 25, cy) left by 210px (15 grid units) so it clears the
		// non-overlapping placement margin around (cx, cy), putting its pin at (cx - 210, cy)
		await page.mouse.move(cx + 25, cy)
		await page.mouse.down()
		await page.mouse.move(cx - 185, cy, { steps: 8 })
		await page.mouse.up()
		await page.waitForTimeout(150)

		// Place an LED via palette click (placed at center, with its pin at (cx, cy))
		await searchInput.fill('LED')
		const ledItem = page.locator('.palette-item').first()
		await ledItem.waitFor({ state: 'visible', timeout: 10_000 })
		await ledItem.click()
		await page.waitForFunction(() => window.engine.state.componentCount >= 2, { timeout: 10_000 })
		await page.waitForTimeout(150)
		await searchInput.fill('')
		const countBeforeWire = await page.evaluate(() => window.engine.state.componentCount)
		console.log(`  [ok] Placed Input and LED from palette (components=${countBeforeWire})`)

		// Nothing copied yet: Paste is disabled. Both parts selected: their different locations show as "Mixed".
		assert((await page.evaluate(() => window.engine.state.actions.paste)) === false, 'Paste is disabled before copying')
		await page.evaluate(() => window.engine.perform('selectAll'))
		const location = page.locator('#prop-location')
		await location.waitFor({ state: 'visible', timeout: 10_000 })
		assert((await location.getAttribute('placeholder')) === 'Mixed' && (await location.inputValue()) === '', 'differing locations show "Mixed"')
		await page.evaluate(() => window.engine.perform('copy'))
		await page.waitForFunction(() => window.engine.state.actions.paste === true, null, { timeout: 10_000 })
		await page.mouse.click(box.x + 40, box.y + box.height - 40)
		await page.waitForFunction(() => window.engine.state.selectionCount === 0, null, { timeout: 10_000 })
		console.log('  [ok] Paste follows the clipboard, multi-selection shows "Mixed"')

		// Wire Input pin (cx - 210, cy) to LED pin (cx, cy)
		await page.mouse.move(cx - 210, cy)
		await page.mouse.down()
		await page.mouse.move(cx, cy, { steps: 10 })
		await page.mouse.up()
		// The wire exists while it is dragged; it is done once its command can be undone
		await page.waitForFunction((prev) => window.engine.state.componentCount > prev && window.engine.state.actions.undo, countBeforeWire, {
			timeout: 10_000,
		})
		const countAfterWire = await page.evaluate(() => window.engine.state.componentCount)

		// Undo + Redo verification
		const undoBtn = page.locator('button[title^="Undo"]')
		const redoBtn = page.locator('button[title^="Redo"]')
		assert(await undoBtn.isEnabled(), 'Undo button should be enabled after wiring')
		const undoLabel = await page.evaluate(() => window.engine.state.undoLabel)
		await undoBtn.click()
		await page.waitForFunction((prev) => window.engine.state.canRedo === true && window.engine.state.componentCount < prev, countAfterWire, { timeout: 10_000 })
		assert(await redoBtn.isEnabled(), 'Redo button should be enabled after Undo')
		await redoBtn.click()
		await page.waitForFunction((target) => window.engine.state.canRedo === false && window.engine.state.componentCount === target, countAfterWire, { timeout: 10_000 })
		console.log(`  [ok] Wired Input->LED (components ${countBeforeWire}->${countAfterWire}) and verified Undo/Redo (${undoLabel})`)

		// Start simulation and click the Input switch body on the canvas
		await page.locator('button[role="tab"]', { hasText: 'Simulate' }).click()
		await page.waitForSelector('.sim-bar', { timeout: 10_000 })
		await page.waitForTimeout(200)
		const beforeClickPng = await circuitCanvas.screenshot()
		await page.mouse.click(cx - 185, cy)
		await page.waitForTimeout(250)
		const afterClickPng = await circuitCanvas.screenshot()
		const pixelsChanged = !beforeClickPng.equals(afterClickPng)
		assert(pixelsChanged, 'Clicking the Input switch on canvas should update rendered pixels')
		console.log(`  [ok] Clicked switch on canvas during simulation (canvas changed: ${pixelsChanged})`)

		// Operate it with the keyboard: Tab focuses it, Space toggles it, Tab past the last part leaves the canvas
		await circuitCanvas.focus()
		await page.keyboard.press('Tab')
		await page.waitForFunction(() => window.engine.value(['simulation', 'state'])?.parts?.focused === 0, null, { timeout: 5_000 })
		await page.waitForTimeout(250)
		const beforeSpacePng = await circuitCanvas.screenshot()
		await page.keyboard.press('Space')
		await page.waitForTimeout(250)
		assert(!beforeSpacePng.equals(await circuitCanvas.screenshot()), 'Space should operate the focused input')
		await page.keyboard.press('Tab')
		assert(await page.evaluate(() => document.activeElement?.tagName !== 'CANVAS'), 'Tab after the last part should leave the canvas')
		console.log('  [ok] Operated the input with Tab and Space')
		await page.locator('button[role="tab"]', { hasText: 'Edit' }).click()
		await page.waitForSelector('.sim-bar', { state: 'detached', timeout: 10_000 })

		// Documentation is untrusted: rendering it loads nothing remote, an image only when clicked
		const remote = []
		const onRequest = (request) => request.url().includes('example.invalid') && remote.push(request.url())
		context.on('request', onRequest)
		// A 1×1 GIF, so that the image loaded on request doesn't fail
		const gif = Buffer.from('R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7', 'base64')
		await context.route('https://example.invalid/**', (route) => route.fulfill({ status: 200, contentType: 'image/gif', body: gif }))
		await page.locator('.inspector [role=tab]', { hasText: 'Docs' }).click()
		await page.locator('.inspector button', { hasText: /^Write$/ }).click()
		await page.locator('.inspector textarea').first().fill(
			[
				'- [x] done',
				'![logo](https://example.invalid/img.png)',
				'<img srcset="https://example.invalid/srcset.png 1x">',
				'<img src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7" srcset="https://example.invalid/srcset2.png">',
				'<picture><source srcset="https://example.invalid/pic.webp"><img alt="p"></picture>',
				'<video poster="https://example.invalid/poster.png" src="https://example.invalid/v.mp4"></video>',
				'<audio src="https://example.invalid/a.mp3"></audio>',
				'<svg><image href="https://example.invalid/svg.png" width="9" height="9"/></svg>',
				'<input type="image" src="https://example.invalid/input.png">',
				'<table background="https://example.invalid/bg.png"><tr><td style="background:url(https://example.invalid/css.png)">x</td></tr></table>',
				'<link rel="stylesheet" href="https://example.invalid/s.css"><object data="https://example.invalid/o"></object>',
			].join('\n\n'),
		)
		await page.locator('.inspector button', { hasText: /^Preview$/ }).click()
		const blocked = page.locator('.inspector .markdown button.md-blocked-image')
		await blocked.first().waitFor({ timeout: 10_000 })
		await page.waitForTimeout(500)
		assert(remote.length === 0, `Documentation loaded remote content without a click: ${remote.join(', ')}`)
		assert((await page.locator('.inspector .markdown input[type=checkbox]').count()) === 1, 'task list checkbox is shown')
		await blocked.first().click()
		await page.waitForFunction(() => document.querySelector('.inspector .markdown img[src*="example.invalid/img.png"]'), null, { timeout: 10_000 })
		context.off('request', onRequest)
		await page.locator('.inspector [role=tab]', { hasText: 'Properties' }).click()
		console.log('  [ok] Documentation loads no remote content, images only when clicked')

		// 5. Open a Truth Table
		await page.locator('aside.sidebar button[role="tab"]', { hasText: 'Project' }).click()
		await page.locator('button.split-btn-menu').click()
		await page.locator('.menu button', { hasText: 'Truth table…' }).click()
		await page.locator('button[type="submit"]', { hasText: 'Create truth table' }).click()
		await page.waitForSelector('.tt-editor', { timeout: 10_000 })
		const firstOutCell = page.locator('[data-cell="0:0"]')
		await firstOutCell.waitFor({ state: 'visible', timeout: 10_000 })
		const beforeCell = (await firstOutCell.textContent())?.trim()
		await firstOutCell.click()
		await page.waitForFunction(
			(prev) => document.querySelector('[data-cell="0:0"]')?.textContent?.trim() !== prev,
			beforeCell,
			{ timeout: 10_000 },
		)
		const afterCell = (await firstOutCell.textContent())?.trim()
		console.log(`  [ok] Created & edited Truth Table (cell 0:0: ${beforeCell} -> ${afterCell})`)

		// 6. Open a Memory Editor
		await page.locator('button.split-btn-menu').click()
		await page.locator('.menu button', { hasText: 'Memory…' }).click()
		await page.locator('button[type="submit"]', { hasText: 'Create memory' }).click()
		await page.waitForSelector('.mem-row .mem-value', { timeout: 10_000 })
		const memCount = await page.locator('.mem-row .mem-value').count()
		assert(memCount > 0, 'Memory editor should render memory cells')
		console.log(`  [ok] Created & opened Memory editor (${memCount} visible cells)`)

		// Reloading returns to the same project and document (kept in the URL)
		await page.evaluate(() => window.engine.flush())
		const place = await page.evaluate(() => ({ project: window.engine.state.project.uuid, doc: window.engine.state.document?.uuid }))
		assert(page.url().includes(`p=${place.project}`), `URL should name the open project (${page.url()})`)
		await page.reload()
		await page.waitForFunction(
			(p) => window.engine?.started && window.engine.state.project?.uuid === p.project && window.engine.state.document?.uuid === p.doc,
			place,
			{ timeout: 30_000 },
		)
		console.log('  [ok] Reload reopened the project and its memory document')

		// 7. Switch back to the circuit and export an image
		await page.locator('.tree-row.circuit-item button.circuit-open', { hasText: circuitName }).first().click()
		await circuitCanvas.waitFor({ state: 'visible', timeout: 10_000 })
		await page.locator('button.topbar-export').click()
		await page.locator('.menu button', { hasText: 'Export circuit image…' }).click()
		await page.waitForSelector('.export-preview img', { timeout: 15_000 })
		const previewSrc = await page.locator('.export-preview img').getAttribute('src')
		assert(previewSrc && previewSrc.startsWith('data:image/svg+xml'), 'SVG preview should render')
		const [download] = await Promise.all([
			page.waitForEvent('download', { timeout: 15_000 }),
			page.locator('button[type="submit"]', { hasText: 'Export' }).click(),
		])
		const suggested = download.suggestedFilename()
		const dlPath = await download.path()
		const dlSize = dlPath ? statSync(dlPath).size : 0
		assert(dlSize > 100, `Exported image should be non-empty (got ${dlSize} bytes)`)
		console.log(`  [ok] Exported circuit image: ${suggested} (${dlSize} bytes)`)

		// 8. Delete the project, then undo
		const projectName = await page.evaluate(() => window.engine.state.project.name)
		await page.locator('button.brand[title="All projects"]').click()
		await page.locator(`button[aria-label="More actions for ${projectName}"]`).click()
		await page.locator('.menu button', { hasText: 'Delete…' }).click()
		await page.locator('.dialog button', { hasText: 'Delete project' }).click()
		await page.waitForFunction((name) => !window.engine.projects.some((p) => p.name === name), projectName, { timeout: 10_000 })
		await page.locator('.toast button', { hasText: 'Undo' }).click()
		await page.waitForFunction((name) => window.engine.projects.some((p) => p.name === name), projectName, { timeout: 10_000 })
		console.log(`  [ok] Deleted “${projectName}” and restored it with Undo`)

		// 9. Switch to German and the European symbol style: the editor restarts in German (UI and Kotlin texts),
		// with the new symbol style, in the same project
		await page.locator('.project-list button.project-open', { hasText: projectName }).first().click()
		await page.waitForSelector('.projects-hero', { state: 'detached', timeout: 15_000 })
		await page.locator('.topbar button[title="Preferences"]').click()
		const languageSelect = page.locator('.prefs select').first()
		await languageSelect.selectOption('de')
		const symbolStyle = page.locator('.prefs .prefs-row', { hasText: 'Symbol style' }).locator('select')
		await symbolStyle.selectOption('IEC')
		await Promise.all([
			page.waitForEvent('load', { timeout: 30_000 }),
			page.locator('.dialog button', { hasText: 'Apply and restart' }).click(),
		])
		await page.waitForFunction((name) => window.engine?.started && window.engine.state.project?.name === name, projectName, {
			timeout: 30_000,
		})
		assert((await page.evaluate(() => document.documentElement.lang)) === 'de', 'the page is German')
		await page.locator('button[role="tab"]', { hasText: 'Simulieren' }).waitFor({ timeout: 10_000 })
		await page.locator('.topbar button[title="Einstellungen"]').waitFor({ timeout: 10_000 })
		const palette = await page.evaluate(() => JSON.stringify(window.engine.palette))
		assert(palette.includes('Schalter'), 'Kotlin component names are German')
		const display = await page.evaluate(async () => JSON.parse(await window.engine.api.displayPreferences()))
		assert(display.some((p) => p.value === 'IEC' && p.label === 'Symbol-Stil'), 'the symbol style is IEC, labelled in German')
		console.log('  [ok] Switched to German and IEC symbols: UI and component names are German, the project stayed open')


		assert(errors.length === 0, `Console/page errors detected:\n${errors.join('\n')}`)
		console.log(`=== PASS: ${label} (0 console errors) ===`)
	} finally {
		await context.close()
	}
}

/**
 * A cold reload into a project in German, with the editor's German catalogs arriving after the shell's (a slow
 * network): the catalogs of both chunks must be kept, with no English leftovers.
 */
async function checkGermanReload(browser) {
	const context = await browser.newContext({ viewport: { width: 1280, height: 800 }, serviceWorkers: 'block' })
	await context.addInitScript(() => localStorage.setItem('antares.language', 'de'))
	const page = await context.newPage()
	try {
		await page.goto(`http://127.0.0.1:${PORT}/?debug=1`)
		await page.locator('.projects-actions button').first().click()
		await page.locator('.dialog button[type="submit"]').click()
		await page.waitForSelector('.projects-hero', { state: 'detached', timeout: 30_000 })
		await page.waitForFunction(() => window.engine.state.circuit, null, { timeout: 15_000 })
		const editorChunk = /\/assets\/editor-[^/]+\.js$/
		await page.route(editorChunk, async (route) => {
			await new Promise((resolve) => setTimeout(resolve, 800))
			await route.continue()
		})
		await page.reload()
		await page.locator('.statusbar').waitFor({ timeout: 30_000 })
		const shown = await page.evaluate(() =>
			[document.querySelector('.skip-link')?.textContent, document.querySelector('.statusbar')?.textContent].join(' | '),
		)
		const english = ['Skip to editor', 'Sidebar', 'Inspector', 'Drag components'].filter((s) => shown.includes(s))
		assert(english.length === 0, `English left after a German reload: ${english.join(', ')} in “${shown}”`)
		console.log('  [ok] A cold reload in German shows no English leftovers')
	} finally {
		await context.close()
	}
}

async function main() {
	if (!existsSync(path.join(DIST, 'index.html'))) {
		throw new Error(`Missing ${DIST}/index.html. Run "pnpm build" first.`)
	}
	const arg = process.argv[2]
	const engines = arg === 'wasm' ? ['wasm'] : arg === 'js' ? ['js'] : ['wasm', 'js']

	const server = await startStaticServer(DIST, PORT)
	const executablePath = findChromium()
	const browser = await chromium.launch({ headless: true, executablePath })
	try {
		for (const eng of engines) {
			await runSuite(browser, eng)
		}
		await checkGermanReload(browser)
	} finally {
		await browser.close()
		server.close()
	}
}

main().catch((err) => {
	console.error(err)
	process.exit(1)
})
