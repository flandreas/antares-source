import { Columns3, Cpu, FileDown, FileUp, Grid2x2, Sigma, Table2 } from 'lucide-react'
import { formatShortcut, isTouch, useStoredState } from '../../hooks'
import type { DocumentEditorProps } from '../registry'
import { useExpressions, useTable } from './api'
import { NotationMenu, useDocumentUndo } from './common'
import { createCircuit, editColumns, exportCsv, ExpressionList, importCsv, saveAs } from './dialogs'
import { KarnaughMap } from './KarnaughMap'
import { TruthTableGrid } from './TruthTableGrid'
import { t } from '../../../i18n/en/truthtableEditor'

/** The truth table document: table and Karnaugh map views, minimized expressions and synthesis. */
export function TruthTableEditor({ state }: DocumentEditorProps) {
	useDocumentUndo()
	const [storedView, setView] = useStoredState<'table' | 'karnaugh'>('antares.truthTableView', 'table')
	const table = useTable()
	const expressions = useExpressions()
	if (!table) return null
	const editable = !!state.document?.editable
	const sequential = table.stateColumnCount > 0
	// Larger tables show the table, keeping the remembered view for others
	const mapAvailable = table.inputs.length <= table.karnaughMaxInputs
	const view = mapAvailable ? storedView : 'table'
	const mapReason = mapAvailable
		? undefined
		: t('karnaughUnavailable', table.karnaughMaxInputs, table.inputs.length)

	return (
		<div className="tt-editor">
			<div className="tt-toolbar">
				<div className="segmented small" role="tablist" aria-label={t('view')}>
					<button type="button" role="tab" aria-selected={view === 'table'} className={view === 'table' ? 'selected' : ''} onClick={() => setView('table')}>
						<Table2 size={14} /> {t('table')}
					</button>
					<button
						type="button"
						role="tab"
						aria-selected={view === 'karnaugh'}
						// Not `disabled`, so the reason shows as tooltip and the tab stays focusable
						aria-disabled={!mapAvailable}
						title={mapReason}
						className={view === 'karnaugh' ? 'selected' : ''}
						onClick={() => mapAvailable && setView('karnaugh')}
					>
						<Grid2x2 size={14} /> {t('karnaughMap')}
					</button>
				</div>
				<span className="tt-spacer" />
				<button
					type="button"
					className="btn btn-sm"
					disabled={!editable || sequential}
					onClick={() => void editColumns(table)}
					title={sequential ? t('stateColumns') : t('columnsTitle')}
				>
					<Columns3 size={14} /> {t('columns')}
				</button>
				<button type="button" className="btn btn-sm" disabled={!editable} onClick={() => void importCsv()}>
					<FileUp size={14} /> {t('importCsv')}
				</button>
				<button type="button" className="btn btn-sm" onClick={() => void exportCsv(table.name)}>
					<FileDown size={14} /> {t('exportCsv')}
				</button>
				<button type="button" className="btn btn-sm btn-primary" onClick={() => void createCircuit('truthTable', table.name, sequential)}>
					<Cpu size={14} /> {t('createCircuit')}
				</button>
			</div>

			<div className="tt-body tt-stackable">
				<div className="tt-main">
					{view === 'table' ? (
						<>
							<p className="tt-tip">
								{editable
									? isTouch
										? t('tableTipTouch')
										: t('tableTip', formatShortcut('Mod+C'), formatShortcut('Mod+V'))
									: t('readOnly')}
							</p>
							<TruthTableGrid table={table} editable={editable} />
						</>
					) : (
						<KarnaughMap table={table} editable={editable} />
					)}
				</div>
				<aside className="tt-side">
					<div className="tt-side-header">
						<h3 className="tt-section-title">{t('minimizedExpressions')}</h3>
						<NotationMenu />
					</div>
					<ExpressionList expressions={expressions ?? []} />
					<button type="button" className="btn btn-sm" onClick={() => void saveAs('truthTable', 'expression', t('expressionsName', table.name), true)}>
						<Sigma size={14} /> {t('saveAsExpressions')}
					</button>
				</aside>
			</div>
		</div>
	)
}
