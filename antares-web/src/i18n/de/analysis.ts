import type { Translation } from '..'
import type { en } from '../en/analysis'

export default {
	issues: 'Probleme',
	probeLog: 'Sonden-Log',
	findUnconnected: 'Offene Anschlüsse finden…',
	statistics: 'Schaltungs-Statistik',
	propagationDelay: 'Schaltverzögerung',
	hierarchy: 'Hierarchie der Teilschaltungen',
	globalTunnels: 'Globale Tunnel',
	clearIssues: 'Die beim Simulieren gefundenen Probleme löschen',
	clearLog: 'Log löschen',
	close: 'Schliessen (Esc)',
	noIssues:
		'Keine Probleme. Unverbundene Eingänge und Entwurfsfehler wie unpassende Bitbreiten erscheinen hier während der Bearbeitung, zusammen mit Problemen, die beim Simulieren gefunden werden.',
	showIssue: 'Zeigen, wo das Problem auftritt',
	error: 'Fehler',
	warning: 'Warnung',
	noLog: 'Sonden mit eingeschaltetem Logging zeichnen hier ihre Werte auf, während die Simulation läuft.',
	time: 'Zeit',
	logTruncated: 'Ältere Einträge werden nicht angezeigt',
} satisfies Translation<typeof en>
