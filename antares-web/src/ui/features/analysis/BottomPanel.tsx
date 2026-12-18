// A panel docked to the bottom of the canvas with the simulation's issues (desktop: `IssuesViewSwing`) and the
// values logged by probes (desktop: `LogViewSwing`). It stays open while working, so issues can be visited in turn.
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { CircleAlert, ScrollText, Trash2, TriangleAlert, X } from 'lucide-react'
import { engine } from '../../../core/engine'
import { isModalOpen } from '../../Dialogs'
import { isTypingTarget } from '../../hooks'
import type { DocumentEditorProps } from '../registry'
import { analysisApi, useIssues, useProbeLog, type Issue } from './api'
import { bottomPanel, useBottomPanel, type BottomTab } from './store'
import { t } from '../../../i18n/en/analysis'

export function BottomPanel({ state }: DocumentEditorProps) {
	const tab = useBottomPanel()
	if (!tab) return null
	return <BottomPanelContent state={state} tab={tab} />
}

function BottomPanelContent({ state, tab }: DocumentEditorProps & { tab: BottomTab }) {
	// Escape also closes the panel from the canvas, once there is no selection that Escape clears first
	const hasSelection = state.selectionCount > 0
	useEffect(() => {
		const onKey = (e: KeyboardEvent) => {
			if (e.key !== 'Escape' || e.defaultPrevented || hasSelection || isTypingTarget(e.target) || isModalOpen()) return
			if (document.querySelector('.menu') || engine.state.breadcrumbs.length > 1) return
			bottomPanel.hide()
		}
		window.addEventListener('keydown', onKey)
		return () => window.removeEventListener('keydown', onKey)
	}, [hasSelection])
	const loaded = useIssues()
	const issues = loaded ?? []
	const errors = issues.filter((i) => i.severity === 'error').length
	return (
		<section
			className="canvas-overlay bottom-left analysis-panel"
			aria-label={tab === 'issues' ? t('issues') : t('probeLog')}
			onKeyDown={(e) => {
				if (e.key === 'Escape') {
					e.stopPropagation()
					bottomPanel.hide()
				}
			}}
		>
			<div className="analysis-panel-card">
				<header className="analysis-panel-header">
					<div className="tabs analysis-tabs" role="tablist">
						<button
							type="button"
							role="tab"
							aria-selected={tab === 'issues'}
							className={tab === 'issues' ? 'selected' : ''}
							onClick={() => bottomPanel.show('issues')}
						>
							{t('issues')}
							{issues.length > 0 && <span className={`analysis-count${errors > 0 ? ' error' : ''}`}>{issues.length}</span>}
						</button>
						<button
							type="button"
							role="tab"
							aria-selected={tab === 'log'}
							className={tab === 'log' ? 'selected' : ''}
							onClick={() => bottomPanel.show('log')}
						>
							{t('probeLog')}
						</button>
					</div>
					<span className="analysis-panel-spacer" />
					<button
						type="button"
						className="icon-btn small"
						title={tab === 'issues' ? t('clearIssues') : t('clearLog')}
						onClick={() => (tab === 'issues' ? analysisApi.clearIssues() : analysisApi.clearLog())}
					>
						<Trash2 size={14} />
					</button>
					<button type="button" className="icon-btn small" title={t('close')} onClick={() => bottomPanel.hide()}>
						<X size={15} />
					</button>
				</header>
				{tab === 'issues' ? <IssuesList issues={loaded} /> : <LogTable simulating={state.mode === 'simulate'} />}
			</div>
		</section>
	)
}

function IssuesList({ issues }: { issues: Issue[] | undefined }) {
	const [selected, setSelected] = useState<number | null>(null)
	// Loading: keep the panel's size without claiming there are no issues
	if (!issues) return <div className="analysis-scroll" />
	if (issues.length === 0) {
		return (
			<div className="analysis-empty">
				{/* One paragraph, as the container lays out its children in a row */}
				<p>{t('noIssues')}</p>
			</div>
		)
	}
	return (
		<div className="analysis-scroll" role="listbox" aria-label={t('issues')}>
			{issues.map((issue) => (
				<button
					key={issue.index}
					type="button"
					role="option"
					aria-selected={selected === issue.index}
					className={`issue-row${selected === issue.index ? ' selected' : ''}`}
					title={issue.canOpen ? t('showIssue') : undefined}
					onClick={() => {
						setSelected(issue.index)
						analysisApi.openIssue(issue.index)
					}}
				>
					{issue.severity === 'error' ? (
						<CircleAlert size={14} className="issue-icon error" aria-label={t('error')} />
					) : (
						<TriangleAlert size={14} className="issue-icon warning" aria-label={t('warning')} />
					)}
					<span className="issue-text">
						<span className="issue-name">{issue.name}</span>
						{issue.description && <span className="issue-description">{issue.description}</span>}
					</span>
					<span className="issue-origin">
						<span className="truncate">{issue.origin}</span>
						{issue.context && <span className="issue-context">{issue.context}</span>}
					</span>
				</button>
			))}
		</div>
	)
}

function LogTable({ simulating }: { simulating: boolean }) {
	const log = useProbeLog()
	const scroller = useRef<HTMLDivElement>(null)
	const stick = useRef(true)
	const rows = log?.rows.length ?? 0

	// Follow new rows while scrolled to the bottom
	useLayoutEffect(() => {
		const el = scroller.current
		if (el && stick.current) el.scrollTop = el.scrollHeight
	}, [rows])
	useEffect(() => {
		stick.current = true
	}, [simulating])

	if (log === undefined) return <div className="analysis-scroll" />
	if (!log || log.columns.length === 0) {
		return (
			<div className="analysis-empty">
				<ScrollText size={14} /> {t('noLog')}
			</div>
		)
	}
	return (
		<div
			className="analysis-scroll"
			ref={scroller}
			onScroll={(e) => {
				const el = e.currentTarget
				stick.current = el.scrollTop + el.clientHeight >= el.scrollHeight - 4
			}}
		>
			<table className="log-table">
				<thead>
					<tr>
						<th>{t('time')}</th>
						{log.columns.map((c, i) => (
							<th key={i}>{c}</th>
						))}
					</tr>
				</thead>
				<tbody>
					{log.truncated && (
						<tr>
							<td colSpan={log.columns.length + 1} className="log-truncated">
								{t('logTruncated')}
							</td>
						</tr>
					)}
					{log.rows.map((r, i) => (
						<tr key={i}>
							<td>{r.time}</td>
							{r.values.map((v, j) => (
								<td key={j}>{v}</td>
							))}
						</tr>
					))}
				</tbody>
			</table>
		</div>
	)
}
