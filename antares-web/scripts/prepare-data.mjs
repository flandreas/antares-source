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

const translations = join(out, 'translations')
mkdirSync(translations)
const bundles = {
	'jabbah-base': 'base',
	'jabbah-draw': 'draw',
	'jabbah-edit': 'edit',
	'jabbah-execution': 'execution',
	'jabbah-app': 'app',
	'jabbah-graph': 'graph',
	antares: 'antares',
}
for (const [bundle, module] of Object.entries(bundles)) {
	for (const lang of ['en', 'de']) {
		const file = join(root, module, 'jvm/rsc', `${bundle}_${lang}.properties`)
		if (existsSync(file)) cpSync(file, join(translations, `${bundle}_${lang}.properties`))
	}
}

// The English translations in one file, which the engine worker fetches at start (see engineHost.ts)
const bundled = {}
for (const file of readdirSync(translations).filter((f) => f.endsWith('_en.properties'))) {
	bundled[file] = readFileSync(join(translations, file), 'utf8')
}
writeFileSync(join(out, 'translations.json'), JSON.stringify(bundled))

const XML_ENTITIES = { quot: '"', apos: "'", amp: '&', lt: '<', gt: '>' }
const unescapeXml = (s) =>
	s.replace(/&(#x?[0-9a-f]+|\w+);/gi, (m, e) =>
		e[0] === '#' ? String.fromCodePoint(parseInt(e.slice(e[1] === 'x' ? 2 : 1), e[1] === 'x' ? 16 : 10)) : (XML_ENTITIES[e] ?? m),
	)

/** The English (or first) name and description of a sample project, read from its `library.xml`. */
function sampleInfo(xml) {
	const texts = {}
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
			const key = path[1]
			if (!(key in texts) || lang === 'en') texts[key] = text
		}
		if (selfClosing || tag.startsWith('?')) path.pop()
	}
	return { name: texts.folder || 'Example', description: texts.desc ?? '' }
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
console.log(`prepared data: ${index.system.length} system libraries, ${index.samples.length} samples`)
