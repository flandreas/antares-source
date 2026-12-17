// Finds a Chromium for Playwright: PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH, else the newest one Playwright downloaded.
import { existsSync, readdirSync } from 'node:fs'
import os from 'node:os'
import path from 'node:path'

export function findChromium() {
	if (process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH) {
		return process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH
	}
	const cache = path.join(os.homedir(), 'Library', 'Caches', 'ms-playwright')
	if (existsSync(cache)) {
		const dirs = readdirSync(cache)
			.filter((d) => d.startsWith('chromium-'))
			.sort()
			.reverse()
		for (const d of dirs) {
			const candidates = [
				path.join(cache, d, 'chrome-mac-arm64', 'Google Chrome for Testing.app', 'Contents', 'MacOS', 'Google Chrome for Testing'),
				path.join(cache, d, 'chrome-mac', 'Google Chrome for Testing.app', 'Contents', 'MacOS', 'Google Chrome for Testing'),
				path.join(cache, d, 'chrome-linux', 'chrome'),
			]
			for (const c of candidates) {
				if (existsSync(c)) return c
			}
		}
	}
	return undefined
}
