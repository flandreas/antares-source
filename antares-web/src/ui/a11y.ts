// Keyboard behaviour of every `role="tablist"` in the app (WAI-ARIA tabs pattern), installed once by Editor.tsx:
// the arrow keys, Home and End select another tab, and the list is a single Tab stop that lands on the selected tab.

const TABBABLE =
	'a[href], button:not(:disabled), input:not(:disabled):not([type="hidden"]), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex="-1"])'

const tabsOf = (list: Element) =>
	[...list.querySelectorAll<HTMLElement>('[role="tab"]')].filter((t) => t.closest('[role="tablist"]') === list && !t.matches(':disabled'))

const visible = (el: HTMLElement) => el.offsetParent !== null || el.getClientRects().length > 0

/**
 * The next (or previous) tabbable element after [tab] that isn't another tab of [list], in document order. Stays in
 * the dialog that contains the list, if any, which keeps focus there.
 */
function nextStop(list: Element, tab: HTMLElement, forward: boolean): HTMLElement | undefined {
	const tabs = tabsOf(list)
	const scope = list.closest('[role="dialog"]') ?? document
	const all = [...scope.querySelectorAll<HTMLElement>(TABBABLE)].filter((el) => !tabs.includes(el) && visible(el) && !el.closest('[inert]'))
	const after = (el: HTMLElement) => !!(tab.compareDocumentPosition(el) & Node.DOCUMENT_POSITION_FOLLOWING)
	return forward ? all.find(after) : all.reverse().find((el) => !after(el))
}

function onKeyDown(e: KeyboardEvent) {
	const tab = e.target instanceof HTMLElement && e.target.getAttribute('role') === 'tab' ? e.target : null
	const list = tab?.closest('[role="tablist"]')
	if (!tab || !list || e.altKey || e.ctrlKey || e.metaKey) return
	if (e.key === 'Tab') {
		const next = nextStop(list, tab, !e.shiftKey)
		if (!next) return
		e.preventDefault()
		next.focus()
		return
	}
	const tabs = tabsOf(list)
	const i = tabs.indexOf(tab)
	const vertical = list.getAttribute('aria-orientation') === 'vertical'
	const target =
		e.key === (vertical ? 'ArrowDown' : 'ArrowRight')
			? tabs[(i + 1) % tabs.length]
			: e.key === (vertical ? 'ArrowUp' : 'ArrowLeft')
				? tabs[(i - 1 + tabs.length) % tabs.length]
				: e.key === 'Home'
					? tabs[0]
					: e.key === 'End'
						? tabs[tabs.length - 1]
						: undefined
	if (!target) return
	e.preventDefault()
	e.stopPropagation()
	target.focus()
	if (target.getAttribute('aria-selected') === 'true') return
	target.click()
	// Selecting a tab may render the tab list anew (e.g. the inspector's): focus the new copy of the tab
	const listClass = list.className
	requestAnimationFrame(() => {
		if (!target.isConnected) refocus(listClass, target.textContent)
	})
}

function refocus(listClass: string, label: string | null) {
	for (const list of document.getElementsByClassName(listClass.split(' ')[0] ?? '')) {
		if (list.getAttribute('role') !== 'tablist' || list.className !== listClass) continue
		const tab = tabsOf(list).find((t) => t.textContent === label)
		if (tab) return tab.focus()
	}
}

/** Tabbing into a tab list focuses its selected tab. */
function onFocusIn(e: FocusEvent) {
	const tab = e.target instanceof HTMLElement && e.target.getAttribute('role') === 'tab' ? e.target : null
	const list = tab?.closest('[role="tablist"]')
	if (!tab || !list || (e.relatedTarget instanceof Node && list.contains(e.relatedTarget))) return
	// Only for keyboard focus: a click focuses the clicked tab, which it then selects
	if (tab.getAttribute('aria-selected') === 'true' || !tab.matches(':focus-visible')) return
	tabsOf(list)
		.find((t) => t.getAttribute('aria-selected') === 'true')
		?.focus()
}

export function installTabListKeyboard() {
	document.addEventListener('keydown', onKeyDown, true)
	document.addEventListener('focusin', onFocusIn)
}
