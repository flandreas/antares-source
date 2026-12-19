// Renders Markdown of circuit documentation and AI answers (the desktop renders it with a Markdown viewer).
// Documentation comes from imported project files, so it is untrusted: marked parses GitHub-flavored Markdown and
// DOMPurify keeps only the elements and attributes that Markdown produces. Nothing in the result loads anything by
// itself: remote images become buttons that load the image when clicked, as fetching them could track readers.
import DOMPurify from 'dompurify'
import { Marked } from 'marked'
import { t } from '../../../i18n/en/docs'

const marked = new Marked({ gfm: true, async: false })

// What Markdown (and the simple HTML people write in it) needs; everything else is removed. No media, embeds, SVG,
// forms or styles: they could load remote content, run code, or imitate or cover the editor's UI
const ALLOWED_TAGS = [
	'a', 'abbr', 'b', 'blockquote', 'br', 'caption', 'code', 'dd', 'del', 'details', 'div', 'dl', 'dt', 'em',
	'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'hr', 'i', 'img', 'input', 'ins', 'kbd', 'li', 'mark', 'ol', 'p', 'pre',
	'q', 's', 'samp', 'small', 'span', 'strong', 'sub', 'summary', 'sup', 'table', 'tbody', 'td', 'tfoot', 'th',
	'thead', 'tr', 'u', 'ul', 'var',
]
// No `srcset`, `poster`, `background`, `style`, `class` or `id`
const ALLOWED_ATTR = ['href', 'src', 'alt', 'title', 'align', 'colspan', 'rowspan', 'start', 'type', 'checked', 'disabled', 'open', 'lang', 'dir']

DOMPurify.addHook('afterSanitizeAttributes', (node) => {
	// Links open in a new tab without access to the editor; in-page anchors stay as they are
	if (node.tagName === 'A' && !node.getAttribute('href')?.startsWith('#')) {
		node.setAttribute('target', '_blank')
		node.setAttribute('rel', 'noopener noreferrer')
	}
	// Only the read-only checkboxes of task lists (`- [x] done`)
	if (node.tagName === 'INPUT') {
		if (node.getAttribute('type') !== 'checkbox') node.remove()
		else node.setAttribute('disabled', '')
	}
	if (node.tagName !== 'IMG') node.removeAttribute('src')
	else if (!node.getAttribute('src')?.startsWith('data:')) {
		// Replaced by a button in [markdownToHtml]
		node.setAttribute('data-blocked-src', node.getAttribute('src') ?? '')
		node.removeAttribute('src')
	}
})

/** Converts Markdown to sanitized HTML. */
export function markdownToHtml(markdown: string): string {
	// The body of a document that loads nothing
	const body = DOMPurify.sanitize(marked.parse(markdown) as string, { ALLOWED_TAGS, ALLOWED_ATTR, ALLOW_DATA_ATTR: false, RETURN_DOM: true }) as HTMLElement
	for (const image of body.querySelectorAll<HTMLImageElement>('img[data-blocked-src]')) {
		const src = image.dataset.blockedSrc ?? ''
		// Only web images can be loaded: a relative source would request a file of the editor itself
		let host = ''
		try {
			if (/^https?:\/\//i.test(src)) host = new URL(src).host
		} catch {
			// Not a valid URL
		}
		if (!host) {
			image.replaceWith(image.alt)
			continue
		}
		const button = document.createElement('button')
		button.type = 'button'
		button.className = 'md-blocked-image'
		button.dataset.blockedSrc = src
		if (image.alt) button.dataset.alt = image.alt
		button.title = t('loadImage', host)
		button.textContent = image.alt ? t('blockedImageAlt', image.alt, host) : t('blockedImage', host)
		image.replaceWith(button)
	}
	// Ids are removed (they could clash with the editor's), so in-page links find their heading by a data attribute
	const slugs = new Map<string, number>()
	for (const heading of body.querySelectorAll<HTMLElement>('h1, h2, h3, h4, h5, h6')) {
		const slug = slugOf(heading.textContent ?? '')
		const n = slugs.get(slug) ?? 0
		slugs.set(slug, n + 1)
		heading.dataset.anchor = n ? `${slug}-${n}` : slug
	}
	return body.innerHTML
}

/** The anchor GitHub gives a heading with [text], e.g. "Usage & tips" → "usage--tips". */
function slugOf(text: string): string {
	return text.trim().toLowerCase().replace(/[^\p{L}\p{N}\s_-]/gu, '').replace(/\s/g, '-')
}

/** The in-page link (`[see](#usage)`) that [target] is (in), if any. */
export function anchorLinkAt(target: EventTarget | null): HTMLAnchorElement | null {
	return target instanceof Element ? target.closest<HTMLAnchorElement>('a[href^="#"]') : null
}

/**
 * Scrolls to the heading that the in-page link [link] in rendered Markdown points to. Click handlers must cancel
 * such clicks: following the link would change the editor's URL.
 */
export function followAnchor(link: HTMLAnchorElement, container: Element) {
	let anchor = link.getAttribute('href')!.slice(1)
	try {
		anchor = decodeURIComponent(anchor)
	} catch {
		// Not encoded
	}
	anchor = anchor.toLowerCase()
	const heading = [...container.querySelectorAll<HTMLElement>('[data-anchor]')].find((h) => h.dataset.anchor === anchor)
	heading?.scrollIntoView({ block: 'start', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
}

/** The button of a remote image that [markdownToHtml] blocked, if [target] is (in) one. */
export function blockedImageAt(target: EventTarget | null): HTMLElement | null {
	return target instanceof Element ? target.closest<HTMLElement>('button.md-blocked-image') : null
}

/**
 * Loads a remote image that [markdownToHtml] blocked, if [target] is one; for click handlers of rendered Markdown,
 * which must also cancel the click (see [blockedImageAt]), as the image may be inside a link.
 */
export function loadBlockedImage(target: EventTarget | null): void {
	const button = blockedImageAt(target)
	if (!button?.dataset.blockedSrc) return
	const image = document.createElement('img')
	image.alt = button.dataset.alt ?? ''
	image.src = button.dataset.blockedSrc
	button.replaceWith(image)
}
