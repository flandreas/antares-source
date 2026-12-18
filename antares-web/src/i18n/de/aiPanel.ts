import type { Translation } from '..'
import type { en } from '../en/aiPanel'

export default {
	title: 'AI-Assistent',
	model: (model) => `Modell: ${model}`,
	newConversationHint: 'Neues Gespräch – bisheriges Gespräch verwerfen. Die Schaltung wird nicht verändert.',
	newConversation: 'Neues Gespräch',
	settingsHint: 'Einstellungen des Assistenten – OpenRouter API-Schlüssel und Modell',
	settings: 'Einstellungen des Assistenten',
	close: 'Schliessen',
	intro:
		'Frag zur offenen Schaltung oder beschreibe, was darin gebaut werden soll. Der Assistent kann Komponenten hinzufügen, verbinden und löschen und Bitbreiten ändern. Alles, was er ändert, lässt sich mit einem einzigen «Rückgängig» zurücknehmen.',
	thinking: 'Denkt nach…',
	placeholder: 'Beschreibe, was gebaut werden soll, oder frag zur Schaltung',
	message: 'Nachricht an den Assistenten',
	composerHint: 'Wird an OpenRouter gesendet · Enter zum Senden',
	stopHint: 'Laufende Anfrage abbrechen',
	stop: 'Stopp',
	sendHint: 'Senden (Enter)',
	send: 'Senden',
	apiKey: 'OpenRouter API-Schlüssel',
	hideKey: 'Schlüssel verbergen',
	showKey: 'Schlüssel anzeigen',
	modelLabel: 'Modell',
	privacy:
		'Der Schlüssel wird nur in diesem Browser gespeichert. Deine Nachrichten und eine Beschreibung der offenen Schaltung (ihre Komponenten und Leitungen) werden direkt an OpenRouter gesendet.',
	getKey: 'Schlüssel erhalten',
	removeKey: 'Schlüssel entfernen',
	done: 'Fertig',
} satisfies Translation<typeof en>
