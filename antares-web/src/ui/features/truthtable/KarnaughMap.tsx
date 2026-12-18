import { useRef, useState, type KeyboardEvent } from 'react'
import { useThemeName } from '../../hooks'
import { truthTableApi, useKarnaugh, inputValue, outputValue, type TableData } from './api'
import { RichName, richSvgText } from './RichName'
import { t } from '../../../i18n/en/truthtableEditor'

const CELL = 48
const MARGIN = 12
const SUBMAP_GAP = 32
const LABEL_LINE = 18

// Implicant colors of the desktop's KarnaughMapView, chosen for contrast in each theme
const LIGHT = ['#d62728', '#1f77b4', '#2ca02c', '#e67e00', '#9467bd', '#8c564b', '#e377c2', '#17a2b8']
const DARK = ['#ff6b68', '#6cb4ff', '#5fd35f', '#ffb454', '#c39bff', '#d9a27a', '#ff8fd0', '#4fd8e8']

/**
 * The Karnaugh map of one output with the implicants of its minimized function, like the desktop's
 * KarnaughMapView. Clicking a cell cycles its value 0 → 1 → X as an undoable edit.
 */
export function KarnaughMap({ table, editable }: { table: TableData; editable: boolean }) {
	const [output, setOutput] = useState(0)
	const [hover, setHover] = useState<number | null>(null)
	const [focused, setFocused] = useState<{ s: number; r: number; c: number }>({ s: 0, r: 0, c: 0 })
	const cellRefs = useRef(new Map<string, SVGGElement>())
	const dark = useThemeName() === 'dark'
	const palette = dark ? DARK : LIGHT
	const column = Math.min(output, table.outputs.length - 1)
	const map = useKarnaugh(table.inputs.length + column)

	if (!map) return null
	if (map.tooManyInputs) {
		return <div className="empty-small">{t('karnaughTooManyInputs', map.maxInputs)}</div>
	}

	const rowCount = map.rowCodes.length
	const columnCount = map.columnCodes.length
	const submaps = map.submapCodes.length
	const activeCell = {
		s: Math.min(focused.s, submaps - 1),
		r: Math.min(focused.r, rowCount - 1),
		c: Math.min(focused.c, columnCount - 1),
	}
	const moveFocus = (s: number, r: number, c: number) => {
		setFocused({ s, r, c })
		cellRefs.current.get(`${s}:${r}:${c}`)?.focus()
	}
	const onCellKeyDown = (e: KeyboardEvent<SVGGElement>, s: number, r: number, c: number, row: number) => {
		if (e.key === 'Enter' || e.key === ' ') {
			e.preventDefault()
			cycle(row)
		} else if (e.key === 'ArrowRight') {
			e.preventDefault()
			const totalCols = submaps * columnCount
			const next = (s * columnCount + c + 1) % totalCols
			moveFocus(Math.floor(next / columnCount), r, next % columnCount)
		} else if (e.key === 'ArrowLeft') {
			e.preventDefault()
			const totalCols = submaps * columnCount
			const next = (s * columnCount + c - 1 + totalCols) % totalCols
			moveFocus(Math.floor(next / columnCount), r, next % columnCount)
		} else if (e.key === 'ArrowDown') {
			e.preventDefault()
			moveFocus(s, (r + 1) % rowCount, c)
		} else if (e.key === 'ArrowUp') {
			e.preventDefault()
			moveFocus(s, (r - 1 + rowCount) % rowCount, c)
		} else if (e.key === 'Home') {
			e.preventDefault()
			moveFocus(s, r, 0)
		} else if (e.key === 'End') {
			e.preventDefault()
			moveFocus(s, r, columnCount - 1)
		}
	}
	const headerWidth = Math.max(56, 14 + 8 * Math.max(map.rowCodes[0].length, map.rowVariables.length + map.columnVariables.length))
	const titleHeight = submaps > 1 ? LABEL_LINE + 6 : 0
	const headerHeight = 2 * LABEL_LINE + 6
	const submapWidth = headerWidth + columnCount * CELL
	const submapHeight = titleHeight + headerHeight + rowCount * CELL
	// Four sub-maps (6 inputs) as 2 × 2, in Gray code order so that neighbors differ in one variable: 00 01 / 10 11
	const square = submaps === 4
	const across = square ? 2 : submaps
	const position = (s: number) => (square ? [[0, 0], [1, 0], [1, 1], [0, 1]][s] : [s, 0])
	const width = 2 * MARGIN + across * submapWidth + (across - 1) * SUBMAP_GAP
	const height = 2 * MARGIN + (square ? 2 : 1) * submapHeight + (square ? SUBMAP_GAP : 0)
	const gridX = (s: number) => MARGIN + position(s)[0] * (submapWidth + SUBMAP_GAP) + headerWidth
	const gridY = (s: number) => MARGIN + position(s)[1] * (submapHeight + SUBMAP_GAP) + titleHeight + headerHeight

	const cycle = (row: number) => {
		if (!editable) return
		truthTableApi.cycleCell(row, table.inputs.length + column)
	}

	const assignment = (row: number) => table.inputs.map((name, i) => `${name}=${inputValue(table, i, row)}`).join(', ')

	return (
		<div className="kmap">
			<div className="kmap-header">
				{table.outputs.length > 1 && (
					<div className="segmented small" role="tablist" aria-label={t('output')}>
						{table.outputs.map((o, i) => (
							<button
								key={i}
								type="button"
								role="tab"
								aria-selected={i === column}
								className={i === column ? 'selected' : ''}
								onClick={() => setOutput(i)}
							>
								<RichName text={o.label} />
							</button>
						))}
					</div>
				)}
				<span className="kmap-tip">
					{editable ? t('karnaughTip') : t('readOnly')}
					{hover !== null && t('hoverRow', hover, assignment(hover))}
				</span>
			</div>
			<div className="kmap-scroll">
				<svg width={width} height={height} viewBox={`0 0 ${width} ${height}`} className="kmap-svg" role="img" aria-label={t('karnaughMap')}>
					{map.submapCodes.map((code, s) => {
						const x0 = gridX(s)
						const y0 = gridY(s)
						const left = x0 - headerWidth
						const top = y0 - headerHeight
						return (
							<g key={s}>
								{submaps > 1 && (
									<text x={x0 + (columnCount * CELL) / 2} y={top - 8} className="kmap-label" textAnchor="middle">
										{richSvgText(map.submapVariables)} = {code}
									</text>
								)}
								<line x1={left + 4} y1={top + 4} x2={x0} y2={y0} className="kmap-diagonal" />
								<text x={x0 - 6} y={top + 13} className="kmap-var" textAnchor="end">
									{richSvgText(map.columnVariables)}
								</text>
								<text x={left + 4} y={y0 - 6} className="kmap-var">
									{richSvgText(map.rowVariables)}
								</text>
								{map.columnCodes.map((c, i) => (
									<text key={i} x={x0 + i * CELL + CELL / 2} y={top + LABEL_LINE + 14} className="kmap-label" textAnchor="middle">
										{c}
									</text>
								))}
								{map.rowCodes.map((c, i) => (
									<text key={i} x={left + headerWidth / 2} y={y0 + i * CELL + CELL / 2 + 4} className="kmap-label" textAnchor="middle">
										{c}
									</text>
								))}
								{map.cells[s].map((cells, r) =>
									cells.map((row, c) => {
										const v = outputValue(table, column, row)
										const cellKey = `${s}:${r}:${c}`
										const isActive = activeCell.s === s && activeCell.r === r && activeCell.c === c
										return (
											<g
												key={`${r}:${c}`}
												ref={(el) => {
													if (el) cellRefs.current.set(cellKey, el)
													else cellRefs.current.delete(cellKey)
												}}
												className={`kmap-cell${editable ? ' editable' : ''}`}
												role="button"
												tabIndex={isActive ? 0 : -1}
												aria-disabled={!editable}
												aria-label={t('cellLabel', row, assignment(row), v)}
												onClick={() => {
													moveFocus(s, r, c)
													cycle(row)
												}}
												onKeyDown={(e) => onCellKeyDown(e, s, r, c, row)}
												onFocus={() => {
													setFocused({ s, r, c })
													setHover(row)
												}}
												onBlur={() => setHover(null)}
												onPointerEnter={() => setHover(row)}
												onPointerLeave={() => setHover(null)}
											>
												<rect x={x0 + c * CELL} y={y0 + r * CELL} width={CELL} height={CELL} />
												<text x={x0 + c * CELL + CELL / 2} y={y0 + r * CELL + CELL / 2 + 6} textAnchor="middle" className={`kmap-value v${v}`}>
													{v}
												</text>
											</g>
										)
									}),
								)}
							</g>
						)
					})}
					{map.implicants.map((imp, i) => (
						<Implicant
							key={i}
							index={i}
							color={palette[i % palette.length]}
							rects={imp.rectangles}
							gridX={gridX}
							gridY={gridY}
							rowCount={rowCount}
							columnCount={columnCount}
						/>
					))}
					{/* Above the implicant outlines, which would otherwise cover them */}
					<g pointerEvents="none">
						{map.cells.map((rows, s) =>
							rows.map((cells, r) =>
								cells.map((row, c) => (
									<text key={`${s}:${r}:${c}`} x={gridX(s) + c * CELL + CELL - 4} y={gridY(s) + r * CELL + CELL - 4} textAnchor="end" className="kmap-index">
										{row}
									</text>
								)),
							),
						)}
					</g>
				</svg>
			</div>
			<div className="kmap-result">
				<code>
					<RichName text={map.expression} />
				</code>
				<ul className="kmap-legend">
					{map.implicants.map((imp, i) => (
						<li key={i}>
							<span className="kmap-swatch" style={{ background: palette[i % palette.length] }} />
							<code>
								<RichName text={imp.text} />
							</code>
						</li>
					))}
				</ul>
			</div>
		</div>
	)
}

/** Outlines the rectangles of one implicant; pieces of a term wrapping around an edge are drawn open towards it. */
function Implicant({
	index,
	color,
	rects,
	gridX,
	gridY,
	rowCount,
	columnCount,
}: {
	index: number
	color: string
	rects: Array<{ submap: number; row: number; column: number; rowSpan: number; columnSpan: number }>
	gridX: (submap: number) => number
	gridY: (submap: number) => number
	rowCount: number
	columnCount: number
}) {
	const inset = 4 + (index % 4) * 3
	const overhang = CELL / 2
	const bySubmap = new Map<number, typeof rects>()
	rects.forEach((r) => bySubmap.set(r.submap, [...(bySubmap.get(r.submap) ?? []), r]))
	return (
		<g pointerEvents="none">
			{[...bySubmap].map(([submap, pieces]) => {
				const wrapsRows = new Set(pieces.map((p) => p.row)).size > 1
				const wrapsColumns = new Set(pieces.map((p) => p.column)).size > 1
				const x0 = gridX(submap)
				const y0 = gridY(submap)
				const clipId = `kmap-clip-${index}-${submap}`
				return (
					<g key={submap}>
						<clipPath id={clipId}>
							<rect x={x0} y={y0} width={columnCount * CELL} height={rowCount * CELL} />
						</clipPath>
						{pieces.map((p, i) => {
							let x = x0 + p.column * CELL + inset
							let y = y0 + p.row * CELL + inset
							let w = p.columnSpan * CELL - 2 * inset
							let h = p.rowSpan * CELL - 2 * inset
							if (wrapsColumns && p.column === 0) {
								x -= overhang
								w += overhang
							}
							if (wrapsColumns && p.column + p.columnSpan === columnCount) w += overhang
							if (wrapsRows && p.row === 0) {
								y -= overhang
								h += overhang
							}
							if (wrapsRows && p.row + p.rowSpan === rowCount) h += overhang
							return (
								<rect
									key={i}
									x={x}
									y={y}
									width={w}
									height={h}
									rx={9}
									clipPath={`url(#${clipId})`}
									fill={color}
									fillOpacity={0.12}
									stroke={color}
									strokeWidth={2.25}
								/>
							)
						})}
					</g>
				)
			})}
		</g>
	)
}
