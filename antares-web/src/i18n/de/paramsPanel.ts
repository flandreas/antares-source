import type { Translation } from '..'
import type { en } from '../en/paramsPanel'

export default {
	noCircuit: 'Öffne eine Schaltung, um ihre Parameter zu definieren.',
	removeTitle: 'Parameter entfernen',
	removeMessage: (name) =>
		`Den Parameter «${name}» entfernen? Ausdrücke, die ihn verwenden, können dann nicht mehr ausgewertet werden. Du kannst dies rückgängig machen.`,
	remove: 'Entfernen',
	definitions: 'Parameterdefinitionen',
	newParameter: 'Neuer Parameter',
	emptyTitle: 'Noch keine Parameter',
	emptyBefore: 'Parameter machen diese Schaltung generisch. Definiere z.B. eine Bitbreite ',
	emptyMiddle: ' und verwende sie als ',
	emptyAfter: ' in Eigenschaften ihrer Teile; jede platzierte Instanz kann dann ihren eigenen Wert setzen.',
	parameters: 'Parameter',
	parameter: (name) => `Parameter «${name}»`,
	readOnly: 'Parameter können nur im Bearbeitungsmodus geändert werden, für Schaltungen des Projekts.',
	name: 'Name',
	type: 'Typ',
	defaultValue: 'Default-Wert',
	semantic: 'Semantik',
	none: 'Keine',
	description: 'Beschreibung',
	cancel: 'Abbrechen',
	apply: 'Anwenden',
	add: 'Hinzufügen',
} satisfies Translation<typeof en>
