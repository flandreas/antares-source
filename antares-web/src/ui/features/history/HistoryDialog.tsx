// Lists kept versions of a circuit (or the deleted circuits of the project) with a preview, and restores one.
import { useEffect, useMemo, useState } from 'react'
import { engine } from '../../../core/engine'
import type { EditorState, ProjectNode } from '../../../core/types'
import { undoBefore } from '../../commands'
import { formatShortcut } from '../../hooks'
import { DialogFrame, dialogs } from '../../Dialogs'
import { offerUndo } from '../../projectActions'
import { circuitPath, keepVersion, storeFolder, type Version } from '.'
import { AUTOSAVE, BEFORE_REMOVAL, ON_LEAVING } from '../../../core/history'
import './history.css'
import { locale } from '../../../i18n'
import { t } from '../../../i18n/en/historyDialog'

const versions = (path: string) => engine.call<Version[]>(['$host', 'versions'], path)
const versionContent = (id: number) => engine.call<string | null>(['$host', 'versionContent'], id)

/** The UUID of the circuit stored at [path]. */
const uuidOf = (path: string) => /([^/]+)\.cir$/.exec(path)?.[1] ?? ''

const dateFormat = new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeStyle: 'short' })
const timeFormat = new Intl.DateTimeFormat(locale, { timeStyle: 'short' })

/** Why a version was kept, in the user's language: the history itself stores its reasons in English. */
function reasonLabel(reason: string): string {
	const labels: Record<string, string> = {
		[AUTOSAVE]: t('reasonAutosave'),
		[BEFORE_REMOVAL]: t('reasonBeforeRemoval'),
		[ON_LEAVING]: t('reasonOnLeaving'),
		Deleted: t('reasonDeleted'),
	}
	return labels[reason] ?? reason
}

/** "Today, 14:32" or "12 Dec 2026, 14:32". */
function when(time: number): string {
	const date = new Date(time)
	return date.toDateString() === new Date().toDateString() ? t('today', timeFormat.format(date)) : dateFormat.format(date)
}

/** Forgets undo [step] of a restore once circuit [uuid] is left (its later edits aren't in any undo history). */
function forgetOnLeaving(uuid: string, step: NonNullable<typeof undoBefore.current>) {
	const unsubscribe = engine.subscribe(() => {
		if (undoBefore.current !== step) return unsubscribe()
		if (engine.state.circuit?.uuid !== uuid || engine.state.document) {
			undoBefore.current = null
			unsubscribe()
		}
	})
}

/** Shows the versions of [circuit], or the deleted circuits of the open project if [circuit] is null. */
export function showHistory(circuit: { uuid: string; name: string } | null) {
	return dialogs.unique<null>('circuit-history', async () => {
		const project = engine.state.project
		if (!project) return null
		let list: Version[]
		if (circuit) {
			const path = circuitPath(circuit.uuid)
			list = path ? await versions(path) : []
		} else {
			// The latest version of each circuit that is no longer in the project
			const existing = new Set<string>()
			const walk = (nodes: ProjectNode[] | null) => nodes?.forEach((n) => (n.kind === 'folder' ? walk(n.children) : existing.add(n.uuid)))
			walk(engine.items)
			const seen = new Set<string>()
			list = (await versions(storeFolder()!)).filter((v) => {
				const uuid = uuidOf(v.path)
				if (existing.has(uuid) || seen.has(uuid)) return false
				seen.add(uuid)
				return true
			})
		}
		return (done) => <HistoryDialog circuit={circuit} versions={list} onClose={() => done(null)} />
	})
}

function HistoryDialog({ circuit, versions, onClose }: { circuit: { uuid: string; name: string } | null; versions: Version[]; onClose: () => void }) {
	const [selected, setSelected] = useState<Version | null>(versions[0] ?? null)
	// undefined while loading, null if it can't be shown, '' for an empty circuit
	const [preview, setPreview] = useState<string | null | undefined>(undefined)
	const [busy, setBusy] = useState(false)
	const deleted = circuit === null

	useEffect(() => {
		if (!selected) return
		let cancelled = false
		setPreview(undefined)
		void (async () => {
			const xml = await versionContent(selected.id)
			const svg = xml ? await engine.api.previewVersion(uuidOf(selected.path), xml) : ''
			// An empty circuit has nothing to draw
			if (!cancelled) setPreview(svg ? `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}` : xml ? '' : null)
		})().catch(() => !cancelled && setPreview(null))
		return () => {
			cancelled = true
		}
	}, [selected])

	const restore = async () => {
		if (!selected) return
		setBusy(true)
		try {
			const uuid = uuidOf(selected.path)
			const xml = await versionContent(selected.id)
			// The version being replaced is kept too, so restoring can be undone
			const before = deleted ? null : await keepVersion(t('beforeRestoring'), uuid)
			if (!xml || !(await engine.api.restoreVersion(uuid, xml))) {
				engine.message('warning', '', t('couldNotRestore'))
				return
			}
			onClose()
			const name = circuit?.name ?? selected.name ?? t('theCircuit')
			if (before === null) {
				engine.message('success', '', t('restored', name))
				return
			}
			// Undone from the notification, or with Undo while the circuit's new undo history is empty
			const undo = async () => {
				if (undoBefore.current === step) undoBefore.current = null
				const previous = await versionContent(before)
				if (previous) await engine.api.restoreVersion(uuid, previous)
			}
			const step = { available: (s: EditorState) => s.circuit?.uuid === uuid, run: () => void undo() }
			undoBefore.current = step
			forgetOnLeaving(uuid, step)
			offerUndo(t('restoredAsOf', name, when(selected.time)), undo)
		} finally {
			setBusy(false)
		}
	}

	const title = deleted ? t('deletedCircuits') : t('historyOf', circuit.name)
	const empty = deleted
		? t('noDeleted')
		: t('noVersions')
	const rows = useMemo(() => versions.map((v) => ({ v, label: deleted ? (v.name ?? t('unnamed')) : when(v.time), detail: deleted ? t('deleted', when(v.time)) : reasonLabel(v.reason) })), [versions, deleted])

	return (
		<DialogFrame title={title} onCancel={onClose} wide>
			{versions.length === 0 ? (
				<div className="dialog-body">
					<p>{empty}</p>
				</div>
			) : (
				<div className="history">
					<div className="history-list" role="listbox" aria-label={deleted ? t('deletedCircuits') : t('versions')}>
						{rows.map(({ v, label, detail }) => (
							<button
								key={v.id}
								type="button"
								role="option"
								aria-selected={selected?.id === v.id}
								className={`history-row${selected?.id === v.id ? ' selected' : ''}`}
								onClick={() => setSelected(v)}
							>
								<span className="history-when truncate">{label}</span>
								<span className="history-reason truncate">{detail}</span>
							</button>
						))}
					</div>
					<div className="history-preview">
						{preview === undefined ? null : preview === null ? (
							<span className="subtle">{t('noPreview')}</span>
						) : preview === '' ? (
							<span className="subtle">{t('emptyCircuit')}</span>
						) : (
							<img src={preview} alt={t('previewAlt')} />
						)}
					</div>
				</div>
			)}
			<div className="dialog-actions">
				<span className="subtle history-note">
					{deleted ? t('restoreAddsNote') : t('restoreReplacesNote', formatShortcut('Mod+Z'))}
				</span>
				<button type="button" className="btn" onClick={onClose}>
					{versions.length === 0 ? t('close') : t('cancel')}
				</button>
				{versions.length > 0 && (
					<button type="button" className="btn btn-primary" disabled={!selected || busy} onClick={() => void restore()}>
						{deleted ? t('restoreCircuit') : t('restoreVersion')}
					</button>
				)}
			</div>
		</DialogFrame>
	)
}
