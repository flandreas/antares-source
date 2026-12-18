// Dialogs of the Tools menu: find unconnected ports (desktop: `FindUnconnectedPortsPanel`), circuit statistics
// (`GraphStatisticsPanel`) and the propagation delay (`CalculatePropagationDelayAction`).
import { useMemo, useState } from 'react'
import { Boxes, TriangleAlert } from 'lucide-react'
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { analysisApi, type Statistics, type UnconnectedScope, type UnconnectedType } from './api'
import { bottomPanel } from './store'
import { t } from '../../../i18n/en/analysisDialogs'
import { formatNumber } from '../../../i18n'

const TYPE_STORAGE_KEY = 'antares.unconnectedType'

const TYPES: Array<{ id: UnconnectedType; label: () => string; description: () => string }> = [
	{ id: 'inputs', label: () => t('typeInputs'), description: () => t('typeInputsDescription') },
	{ id: 'outputs', label: () => t('typeOutputs'), description: () => t('typeOutputsDescription') },
	{ id: 'all', label: () => t('typeAll'), description: () => t('typeAllDescription') },
]

function storedType(): UnconnectedType {
	try {
		const stored = localStorage.getItem(TYPE_STORAGE_KEY)
		return TYPES.some((x) => x.id === stored) ? (stored as UnconnectedType) : 'inputs'
	} catch {
		return 'inputs'
	}
}

/** Asks what to look for, then lists the results in the issues panel like the desktop. */
export function showFindUnconnected(initialScope: UnconnectedScope = 'circuit') {
	return dialogs.custom<null>((done) => <FindUnconnectedDialog initialScope={initialScope} onClose={() => done(null)} />, 'find-unconnected')
}

function FindUnconnectedDialog({ initialScope, onClose }: { initialScope: UnconnectedScope; onClose: () => void }) {
	const hasCircuit = !!engine.state.circuit
	const [scope, setScope] = useState<UnconnectedScope>(hasCircuit ? initialScope : 'project')
	const [type, setType] = useState<UnconnectedType>(storedType)
	const [nothing, setNothing] = useState(false)

	const run = async () => {
		try {
			localStorage.setItem(TYPE_STORAGE_KEY, type)
		} catch {
			// Storage unavailable
		}
		const count = await analysisApi.unconnected(scope, type)
		if (count > 0) {
			onClose()
			bottomPanel.show('issues')
		} else setNothing(true)
	}

	return (
		<DialogFrame title={t('findUnconnectedTitle')} onCancel={onClose}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					void run()
				}}
			>
				<div className="dialog-body analysis-form">
					<div className="field">
						<span className="field-label">{t('searchIn')}</span>
						<div className="segmented" role="radiogroup" aria-label={t('searchIn')}>
							{(
								[
									['circuit', t('scopeCircuit', engine.state.circuit?.name ?? '')],
									['project', t('scopeProject')],
								] as const
							).map(([id, label]) => (
								<button
									key={id}
									type="button"
									role="radio"
									aria-checked={scope === id}
									className={scope === id ? 'selected' : ''}
									disabled={id === 'circuit' && !hasCircuit}
									onClick={() => {
										setScope(id)
										setNothing(false)
									}}
								>
									<span className="truncate">{label}</span>
								</button>
							))}
						</div>
					</div>
					<div className="field">
						<span className="field-label">{t('lookFor')}</span>
						<div className="analysis-options" role="radiogroup" aria-label={t('lookFor')}>
							{TYPES.map((option) => (
								<label key={option.id} className={`analysis-option${type === option.id ? ' selected' : ''}`}>
									<input
										type="radio"
										name="unconnected-type"
										checked={type === option.id}
										onChange={() => {
											setType(option.id)
											setNothing(false)
										}}
									/>
									<span>
										<strong>{option.label()}</strong>
										<span>{option.description()}</span>
									</span>
								</label>
							))}
						</div>
					</div>
					{nothing && (
						<div className="analysis-result-ok" role="status">
							{scope === 'project' ? t('nothingFoundProject') : t('nothingFoundCircuit')}
						</div>
					)}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={onClose}>
						{t('close')}
					</button>
					<button type="submit" className="btn btn-primary" autoFocus>
						{t('find')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}

/** ---- Statistics */

type StatisticsTab = 'immediate' | 'flat' | 'deep'

const STATISTICS_TABS: Array<{ id: StatisticsTab; label: () => string; description: () => string }> = [
	{ id: 'immediate', label: () => t('tabImmediate'), description: () => t('tabImmediateDescription') },
	{ id: 'flat', label: () => t('tabFlat'), description: () => t('tabFlatDescription') },
	{ id: 'deep', label: () => t('tabDeep'), description: () => t('tabDeepDescription') },
]

/** Counts the components of the displayed (sub-)circuit. */
export function showStatistics() {
	return dialogs.unique<null>('circuit-statistics', async () => {
		const statistics = await analysisApi.statistics()
		if (!statistics) return null
		return (done) => <StatisticsDialog statistics={statistics} onClose={() => done(null)} />
	})
}

function StatisticsDialog({ statistics, onClose }: { statistics: Statistics; onClose: () => void }) {
	const [tab, setTab] = useState<StatisticsTab>('immediate')
	const entries = statistics[tab]
	const total = useMemo(() => entries.reduce((sum, e) => sum + e.count, 0), [entries])
	const info = STATISTICS_TABS.find((x) => x.id === tab)!
	return (
		<DialogFrame title={t('statisticsOf', statistics.circuit)} onCancel={onClose}>
			<div className="tabs analysis-dialog-tabs" role="tablist">
				{STATISTICS_TABS.map((x) => (
					<button
						key={x.id}
						type="button"
						role="tab"
						aria-selected={tab === x.id}
						className={tab === x.id ? 'selected' : ''}
						onClick={() => setTab(x.id)}
					>
						{x.label()}
					</button>
				))}
			</div>
			<p className="analysis-dialog-hint">{info.description()}</p>
			<div className="statistics-list" role="table" aria-label={t('statisticsTable', info.label())}>
				{entries.length === 0 && <div className="empty-small">{t('circuitEmpty')}</div>}
				{entries.map((e) => (
					<div key={`${e.subCircuit}:${e.name}`} className="statistics-row" role="row">
						<span className="statistics-count" role="cell">
							{formatNumber(e.count)}
						</span>
						<span className={`statistics-name${e.scripted ? ' scripted' : ''}`} role="cell">
							{e.subCircuit && <Boxes size={13} aria-label={t('subCircuit')} />}
							<span className="truncate">{e.name}</span>
						</span>
					</div>
				))}
			</div>
			<div className="dialog-actions analysis-dialog-footer">
				<span className="subtle">{t('statisticsSummary', total, entries.length, statistics.nets[tab])}</span>
				<button type="button" className="btn btn-primary" onClick={onClose} autoFocus>
					{t('close')}
				</button>
			</div>
		</DialogFrame>
	)
}

/** ---- Propagation delay */

/** Calculates the longest propagation delay through the open circuit. */
export function showPropagationDelay() {
	return dialogs.unique<null>('propagation-delay', async () => {
		const delay = await analysisApi.propagationDelay()
		const circuit = engine.state.circuit?.name ?? ''
		return (done) => (
			<DialogFrame title={t('propagationDelay')} onCancel={() => done(null)}>
				<div className="dialog-body">
					{delay < 0 ? (
						<div className="analysis-delay undefined">
							<TriangleAlert size={18} />
							<span>{t('delayUndefined', circuit)}</span>
						</div>
					) : (
						<div className="analysis-delay">
							<span className="analysis-delay-value">
								{formatNumber(delay)} <small>ns</small>
							</span>
							<span>{t('delayExplanation', circuit)}</span>
						</div>
					)}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn btn-primary" onClick={() => done(null)} autoFocus>
						{t('close')}
					</button>
				</div>
			</DialogFrame>
		)
	})
}
