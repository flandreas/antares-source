import type { Translation } from '..'
import type { en } from '../en/ai'

export default {
	show: 'KI-Assistent',
	hide: 'KI-Assistent ausblenden',
	toggle: 'KI-Assistent ein-/ausblenden',
	title: 'KI-Assistent',
	noApiKey: 'Kein OpenRouter API-Schlüssel konfiguriert. Trage den Schlüssel in den Einstellungen des Assistenten ein.',
	versionReason: 'Vor Änderungen durch den KI-Assistenten',
	apply: 'Übernehmen',
	dontApply: 'Nicht übernehmen',
	cancelled: 'Anfrage abgebrochen.',
	unexpected: 'Unerwarteter Fehler bei der Kommunikation mit dem Assistenten.',
	timedOut: 'Zeitüberschreitung der Anfrage',
	unreachable: (reason) => `Der Assistent konnte nicht erreicht werden: ${reason}`,
	unreadable: 'Der Assistent hat eine unlesbare Antwort geliefert.',
	empty: 'Der Assistent hat eine leere Antwort geliefert.',
	rejectedKey: (status) => `OpenRouter hat den API-Schlüssel abgelehnt (Status ${status}). Prüfe den Schlüssel in den Einstellungen des Assistenten.`,
	rateLimit: 'OpenRouter-Limit erreicht. Bitte in einem Moment erneut versuchen.',
	status: (status) => `OpenRouter hat Status ${status} geliefert.`,
	statusDetail: (status, detail) => `OpenRouter hat Status ${status} geliefert: ${detail}`,
} satisfies Translation<typeof en>
