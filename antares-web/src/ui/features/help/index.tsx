// Help pages of the online user manual (desktop: HelpComponentAction, HelpLibraryItemAction, DocumentationAction).
import { BookOpen, Bug, CircleHelp } from 'lucide-react'
import { engine } from '../../../core/engine'
import type { MenuEntry } from '../../Menu'
import { appMenuContributions, register, shortcutDocs } from '../registry'
import { sessionQuery } from './sessionQuery'
import { t } from '../../../i18n/en/help'

const SHORTCUT = 'F1'

function openPage(url: string) {
	window.open(url, '_blank', 'noopener,noreferrer')
}

// Read synchronously by menus and F1, so they are watched all the time
const selectionUrlQuery = sessionQuery<string | null>('help.selectionUrl')
const manualUrlQuery = sessionQuery<string>('help.manualUrl')

/** The help page of the single selected component, if any. */
const selectionUrl = () => (engine.state.circuit ? (selectionUrlQuery() ?? null) : null)

export function openManual() {
	const url = manualUrlQuery()
	if (url) openPage(url)
	else void engine.api.help.manualUrl().then(openPage)
}

/** A new issue on the issue tracker, prefilled with the version, engine and browser (shown to the user before sending). */
export function reportIssueUrl(): string {
	const body = [
		'**What happened?**',
		'',
		'',
		'**What did you expect?**',
		'',
		'',
		'**Steps to reproduce**',
		'1. ',
		'',
		'---',
		`Antares web editor ${__APP_VERSION__} · engine: ${engine.engineKind ?? 'not started'} · ${navigator.userAgent}`,
	].join('\n')
	return `https://github.com/flandreas/antares-source/issues/new?body=${encodeURIComponent(body)}`
}

export function manualUrl(): string {
	return manualUrlQuery() || 'https://www.antarescircuit.io/user-manual/'
}

/** The palette element whose help page is watched; one at a time, for its context menu. */
let paletteWatch: { key: string; unwatch: () => void } | null = null

/** The help page of palette element [key]: null if it has none, undefined until known. */
function paletteUrl(key: string): string | null | undefined {
	if (paletteWatch?.key !== key) {
		paletteWatch?.unwatch()
		paletteWatch = { key, unwatch: engine.watch(['help', 'paletteUrl'], [key]) }
	}
	return engine.value<string | null>(['help', 'paletteUrl'], [key])
}

/** Context menu entries for a palette element: its help page, if it has one. */
export function paletteHelpEntries(key: string): MenuEntry[] {
	const url = paletteUrl(key)
	// Not known yet when the menu opens for the first time: look it up when chosen
	const open = () => {
		if (url) openPage(url)
		else
			void engine.api.help.paletteUrl(key).then((u) => {
				if (u) openPage(u)
				else engine.message('info', t('help'), t('noHelpPage'))
			})
	}
	return [
		{
			label: url === null ? t('noHelp') : t('helpForComponent'),
			icon: <CircleHelp size={15} />,
			disabled: url === null,
			onSelect: open,
		},
	]
}

/** Context menu entry for the selected component: its help page, if it has one. */
export function selectionHelpEntries(): MenuEntry[] {
	const url = selectionUrl()
	return url ? [{ label: t('helpForComponent'), icon: <CircleHelp size={15} />, shortcut: SHORTCUT, onSelect: () => openPage(url) }] : []
}

register(appMenuContributions.help, (c) => c.id, {
	id: 'help',
	entries: () => {
		const url = selectionUrl()
		return [
			{ label: t('userManual'), icon: <BookOpen size={15} />, onSelect: openManual },
			{ label: t('reportIssue'), icon: <Bug size={15} />, onSelect: () => openPage(reportIssueUrl()) },
			{
				label: t('helpForSelected'),
				icon: <CircleHelp size={15} />,
				shortcut: SHORTCUT,
				disabled: !url,
				onSelect: () => url && openPage(url),
			},
		]
	},
})

// F1 opens the help of the selected component, or the user manual
const onKey = (e: KeyboardEvent) => {
	if (e.key !== 'F1' || e.metaKey || e.ctrlKey || e.altKey || document.querySelector('.dialog-backdrop, .projects-home')) return
	e.preventDefault()
	const url = selectionUrl()
	if (url) openPage(url)
	else openManual()
}
window.addEventListener('keydown', onKey)
import.meta.hot?.dispose(() => window.removeEventListener('keydown', onKey))

// Keyed without the label, which can't be looked up while modules load
register(shortcutDocs, (d) => `${d.group}/${d.keys}`, {
	group: 'Help',
	get label() {
		return t('helpForSelected')
	},
	keys: SHORTCUT,
})
