// Copies the static data the web editor needs (system libraries, sample projects and
// translation bundles) from the Kotlin modules into `public/data`, and writes an index.
import { cpSync, existsSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const out = resolve(root, 'antares-web/public/data')

rmSync(out, { recursive: true, force: true })
mkdirSync(out, { recursive: true })

const libraries = join(root, 'antares/jvm/rsc/libraries')
cpSync(libraries, join(out, 'libraries'), { recursive: true })

const samples = join(root, 'antares/samples/projects')
cpSync(samples, join(out, 'samples'), { recursive: true, filter: (src) => !src.includes('/history') })

const bundles = {
	'jabbah-base': 'base',
	'jabbah-draw': 'draw',
	'jabbah-edit': 'edit',
	'jabbah-execution': 'execution',
	'jabbah-app': 'app',
	'jabbah-graph': 'graph',
	antares: 'antares',
}
// The translation bundles of each language in one file, `translations-<lang>.json`, keyed by file name; the engine
// worker fetches the UI language's (and English) at start (see engineHost.ts)
for (const lang of ['en', 'de']) {
	const bundled = {}
	for (const [bundle, module] of Object.entries(bundles)) {
		const file = join(root, module, 'jvm/rsc', `${bundle}_${lang}.properties`)
		if (existsSync(file)) bundled[`${bundle}_${lang}.properties`] = readFileSync(file, 'utf8')
	}
	writeFileSync(join(out, `translations-${lang}.json`), JSON.stringify(bundled))
}

const XML_ENTITIES = { quot: '"', apos: "'", amp: '&', lt: '<', gt: '>' }
const unescapeXml = (s) =>
	s.replace(/&(#x?[0-9a-f]+|\w+);/gi, (m, e) =>
		e[0] === '#' ? String.fromCodePoint(parseInt(e.slice(e[1] === 'x' ? 2 : 1), e[1] === 'x' ? 16 : 10)) : (XML_ENTITIES[e] ?? m),
	)

/**
 * The English (or first) name and description of a sample project, read from its `library.xml`, and the German ones
 * if it has them.
 */
function sampleInfo(xml) {
	const texts = { en: {}, de: {} }
	const path = []
	for (const [, close, tag, attrs, selfClosing] of xml.matchAll(/<(\/?)([\w:]+)([^>]*?)(\/?)>/g)) {
		if (close) {
			path.pop()
			continue
		}
		path.push(tag)
		const at = path.join('>')
		if (at === 'project>folder>libraryFolder>name>translation' || at === 'project>desc>translation') {
			const lang = /lang='([^']*)'/.exec(attrs)?.[1]
			const text = unescapeXml(/text='([^']*)'/.exec(attrs)?.[1] ?? '').trim()
			const key = path[1] === 'folder' ? 'name' : 'description'
			if (!(key in texts.en) || lang === 'en') texts.en[key] = text
			if (lang === 'de') texts.de[key] = text
		}
		if (selfClosing || tag.startsWith('?')) path.pop()
	}
	const name = texts.en.name || 'Example'
	const description = texts.en.description ?? ''
	const de = texts.de.name || texts.de.description ? { name: texts.de.name || name, description: texts.de.description || description } : undefined
	return { name, description, ...(de && { de }) }
}

// Index of every library directory and its circuit files, so the app can preload them, with the names and
// descriptions of the samples for the start screen
const index = {}
for (const [kind, dir] of [['system', join(out, 'libraries')], ['samples', join(out, 'samples')]]) {
	index[kind] = readdirSync(dir, { withFileTypes: true })
		.filter((d) => d.isDirectory())
		.map((d) => ({
			uuid: d.name,
			circuits: readdirSync(join(dir, d.name))
				.filter((f) => f.endsWith('.cir'))
				.map((f) => f.slice(0, -4)),
			...(kind === 'samples' ? sampleInfo(readFileSync(join(dir, d.name, 'library.xml'), 'utf8')) : {}),
		}))
}
writeFileSync(join(out, 'index.json'), JSON.stringify(index))

// All system library files in one bundle, keyed by their path in the editor's file store
const system = { 'system/dictionary.xml': readFileSync(join(out, 'libraries/dictionary.xml'), 'utf8') }
for (const lib of index.system) {
	system[`system/${lib.uuid}/library.xml`] = readFileSync(join(out, 'libraries', lib.uuid, 'library.xml'), 'utf8')
	for (const c of lib.circuits) {
		system[`system/${lib.uuid}/${c}.cir`] = readFileSync(join(out, 'libraries', lib.uuid, `${c}.cir`), 'utf8')
	}
}
writeFileSync(join(out, 'system.json'), JSON.stringify(system))
rmSync(join(out, 'libraries'), { recursive: true })

// Each sample's files in one bundle, `samples/<uuid>.json`, keyed by their path in the editor's file store, so that
// opening a sample takes one request
for (const sample of index.samples) {
	const dir = join(out, 'samples', sample.uuid)
	const files = { [`samples/${sample.uuid}/library.xml`]: readFileSync(join(dir, 'library.xml'), 'utf8') }
	for (const c of sample.circuits) files[`samples/${sample.uuid}/${c}.cir`] = readFileSync(join(dir, `${c}.cir`), 'utf8')
	writeFileSync(join(out, 'samples', `${sample.uuid}.json`), JSON.stringify(files))
	rmSync(dir, { recursive: true })
}
rmSync(join(out, 'samples', 'dictionary.xml'), { force: true })
console.log(`prepared data: ${index.system.length} system libraries, ${index.samples.length} samples`)
