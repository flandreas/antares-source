// Renders Markdown of circuit documentation and AI answers (the desktop renders it with a Markdown viewer).
// Documentation comes from imported project files, so it is untrusted: marked parses GitHub-flavored Markdown and
// DOMPurify removes everything that could run code or restyle the editor from the resulting HTML.
import DOMPurify from 'dompurify'
import { Marked } from 'marked'
import { t } from '../../../i18n/en/docs'

const marked = new Marked({ gfm: true, async: false })

// Links open in a new tab without access to the editor; in-page anchors stay as they are. Images other than
// embedded (`data:`) ones load only when clicked (see `loadBlockedImage`), as fetching them could track readers
DOMPurify.addHook('afterSanitizeAttributes', (node) => {
	if (node.tagName === 'A' && !node.getAttribute('href')?.startsWith('#')) {
		node.setAttribute('target', '_blank')
		node.setAttribute('rel', 'noopener noreferrer')
	}
	const src = node.tagName === 'IMG' ? node.getAttribute('src') : null
	if (src && !src.startsWith('data:')) {
		let host = src
		try {
			host = new URL(src, location.href).host
		} catch {
			// Keep the text as it is
		}
		const alt = node.getAttribute('alt')
		node.removeAttribute('src')
		node.removeAttribute('srcset')
		node.setAttribute('data-blocked-src', src)
		node.setAttribute('alt', alt ? t('blockedImageAlt', alt, host) : t('blockedImage', host))
		node.setAttribute('title', t('loadImage', host))
		node.classList.add('md-blocked-image')
	}
})

/** Loads a remote image that [markdownToHtml] blocked, if [target] is one; for click handlers of rendered Markdown. */
export function loadBlockedImage(target: EventTarget | null): void {
	if (!(target instanceof HTMLImageElement) || !target.dataset.blockedSrc) return
	target.src = target.dataset.blockedSrc
	delete target.dataset.blockedSrc
	target.classList.remove('md-blocked-image')
	target.removeAttribute('title')
	target.alt = ''
}

/** Converts Markdown to sanitized HTML. */
export function markdownToHtml(markdown: string): string {
	return DOMPurify.sanitize(marked.parse(markdown) as string, {
		// Inline styles and forms could imitate or cover the editor's UI
		FORBID_TAGS: ['style', 'form'],
		FORBID_ATTR: ['style'],
	})
}
