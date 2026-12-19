// The memory contents editor (desktop: AddressableContentsPanel/AddressableDisplayPanel), used for memory items
// and for the contents of RAM/ROM/lookup table components. Rows are virtualized, so large memories stay fast.
import { useEffect, useId, useLayoutEffect, useRef, useState, type ReactNode } from 'react'
import { ChevronDown, ChevronLeft, ChevronRight, Download, Eraser, Locate, MoreHorizontal, PaintBucket, Upload } from 'lucide-react'
import { engine } from '../../../core/engine'
import { dialogs, DialogFrame } from '../../Dialogs'
import { MenuButton, type MenuEntry } from '../../Menu'
import { download, fileNameOf } from '../../projectActions'
import { showToast } from '../../Toasts'
import { formatShortcut, isMac, useMediaQuery, useStoredState } from '../../hooks'
import {
	formatAddress,
	memoryApi,
	parseAddress,
	useMemoryCells,
	useMemoryInfo,
	valueChars,
	type DumpFormat,
	type MemoryCells,
	type MemoryInfo,
	type MemoryTarget,
	type ValueFormat,
} from './api'
import { t } from '../../../i18n/en/memoryView'

/** The height of a row, taller for fingers */
const ROW_H = 24
const TOUCH_ROW_H = 32
const HEAD_H = 28
/** Rows per page; memories with more rows (e.g. 2^20 cells in one column) are shown page by page */
const PAGE_ROWS = 1 << 16
const OVERSCAN = 6
const LAYOUTS = [1, 4, 8, 16]
/** Most cells copied at once */
const MAX_COPY = 1 << 16
const FORMATS: ValueFormat[] = ['hex', 'dec', 'oct', 'bin']

type Field = 'value' | 'comment'

interface Selection {
	anchor: number
	focus: number
	field: Field
}

interface Editing {
	address: number
	field: Field
	text: string
	/** The number format [text] is written in */
	format: ValueFormat
	/** Why the engine refused [text], when reopened for correction */
	invalid?: string
}

/** Characters of a value in each format; others are refused as they are typed. */
const VALUE_CHARS: Record<ValueFormat, RegExp> = { hex: /^[0-9a-f]*$/i, dec: /^-?[0-9]*$/, oct: /^[0-7]*$/, bin: /^[01]*$/ }

/** Shows the memory of [target], or [empty] if there is none. */
export function MemoryView({ target, empty, notice }: { target: MemoryTarget; empty?: ReactNode; notice?: (info: MemoryInfo) => ReactNode }) {
	const info = useMemoryInfo(target)
	if (info === undefined) return null
	if (!info) return <>{empty ?? null}</>
	return <MemoryEditor target={target} info={info} notice={notice?.(info)} />
}

const COLUMNS_KEY = 'antares.memory.columns'

/** The width of a digit in the cells' monospace font, in pixels. */
function useCharWidth(): number {
	const [width, setWidth] = useState(7.5)
	useEffect(() => {
		const probe = document.createElement('span')
		probe.className = 'mem-grid'
		probe.style.cssText = 'position:absolute;visibility:hidden;min-width:0'
		probe.textContent = '0'.repeat(10)
		document.body.append(probe)
		setWidth(probe.getBoundingClientRect().width / 10 || 7.5)
		probe.remove()
	}, [])
	return width
}

function readStoredColumns(): number | null {
	try {
		const raw = localStorage.getItem(COLUMNS_KEY)
		if (raw === null) return null
		const parsed = JSON.parse(raw) as unknown
		return typeof parsed === 'number' && LAYOUTS.includes(parsed) ? parsed : null
	} catch {
		return null
	}
}

function MemoryEditor({ target, info, notice }: { target: MemoryTarget; info: MemoryInfo; notice: ReactNode }) {
	const perRowId = useId()
	const [format, setFormat] = useStoredState<ValueFormat>('antares.memory.format', 'hex')
	const [userLayout, setUserLayout] = useState<number | null>(readStoredColumns)
	const [toolbarWidth, setToolbarWidth] = useState(900)
	const charWidth = useCharWidth()
	// Without a chosen layout, as many cells per row as fit the width, e.g. fewer for binary values
	const fitCols = (n: number) =>
		(Math.max(valueChars(info.addressWidth, addressFormatFor(format)), 7) + 4 + n * (Math.max(valueChars(info.dataWidth, format), 2) + 2)) *
			charWidth <=
		toolbarWidth
	const defaultCols = [16, 8].find(fitCols) ?? 4
	const cols = userLayout ?? defaultCols
	const setLayout = (n: number) => {
		setUserLayout(n)
		try {
			localStorage.setItem(COLUMNS_KEY, JSON.stringify(n))
		} catch {
			// Storage unavailable
		}
	}
	const single = cols === 1
	const { maxAddress, dataWidth, addressWidth, editable } = info
	const addressFormat = addressFormatFor(format)

	const [sel, setSel] = useState<Selection>({ anchor: 0, focus: 0, field: 'value' })
	const [editing, setEditing] = useState<Editing | null>(null)
	/** Edits being committed, shown in their cells until the engine has applied them */
	const [pending, setPending] = useState<Editing[]>([])
	const [page, setPage] = useState(0)
	const [scrollTop, setScrollTop] = useState(0)
	const [height, setHeight] = useState(400)
	const [goTo, setGoTo] = useState('')

	const viewRef = useRef<HTMLDivElement>(null)
	const scroller = useRef<HTMLDivElement>(null)
	const grid = useRef<HTMLDivElement>(null)
	const goToInput = useRef<HTMLInputElement>(null)
	const reveal = useRef<number | null>(null)
	const dragging = useRef(false)
	/** Set while the editor is closed by a key, so the blur that follows doesn't commit it (again) */
	const closing = useRef(false)
	/** The latest selection and editor, for checks after asynchronous calls */
	const latest = useRef({ sel, editing })
	latest.current = { sel, editing }

	const rowH = useMediaQuery('(pointer: coarse)') ? TOUCH_ROW_H : ROW_H
	const totalRows = Math.floor(maxAddress / cols) + 1
	const pages = Math.ceil(totalRows / PAGE_ROWS)
	const pageStart = page * PAGE_ROWS
	const pageRows = Math.min(PAGE_ROWS, totalRows - pageStart)
	const bodyH = Math.max(0, height - HEAD_H)
	const visibleRows = Math.max(1, Math.floor(bodyH / rowH))

	// Keep the selection and page valid when the memory shrinks (e.g. a smaller address width)
	const clampAddress = (a: number) => Math.max(0, Math.min(maxAddress, a))
	useEffect(() => {
		if (sel.anchor > maxAddress || sel.focus > maxAddress) setSel((s) => ({ ...s, anchor: clampAddress(s.anchor), focus: clampAddress(s.focus) }))
		if (page >= pages) setPage(pages - 1)
		if (!single && sel.field === 'comment') setSel((s) => ({ ...s, field: 'value' }))
	}, [maxAddress, pages, single])

	useEffect(() => {
		const el = scroller.current!
		const view = viewRef.current
		const update = () => {
			setHeight(el.clientHeight)
			if (view) setToolbarWidth(view.clientWidth)
		}
		const observer = new ResizeObserver(update)
		observer.observe(el)
		if (view) observer.observe(view)
		update()
		return () => observer.disconnect()
	}, [])

	// Scrolls a requested address into view once its page is rendered
	useLayoutEffect(() => {
		const address = reveal.current
		const el = scroller.current
		if (address === null || !el) return
		const row = Math.floor(address / cols)
		const p = Math.floor(row / PAGE_ROWS)
		if (p !== page) {
			setPage(p)
			return
		}
		reveal.current = null
		const top = (row - pageStart) * rowH
		// Jumps to far away cells center them, small moves just keep them visible
		if (top + rowH < el.scrollTop - bodyH || top > el.scrollTop + 2 * bodyH) el.scrollTop = top - (bodyH - rowH) / 2
		else if (top < el.scrollTop) el.scrollTop = top
		else if (top + rowH > el.scrollTop + bodyH) el.scrollTop = top + rowH - bodyH
		// Columns are revealed by their header cell, right of the sticky address column
		const head = grid.current?.querySelector('.mem-head')
		const cell = head?.children[single ? 1 : (address % cols) + 1]
		if (!head || !cell) return
		const origin = el.getBoundingClientRect().left + el.clientLeft - el.scrollLeft
		const left = cell.getBoundingClientRect().left - origin
		const right = left + cell.getBoundingClientRect().width
		const sticky = head.children[0].getBoundingClientRect().width
		if (left - sticky < el.scrollLeft) el.scrollLeft = left - sticky
		else if (right > el.scrollLeft + el.clientWidth) el.scrollLeft = right - el.clientWidth
	})

	const select = (focus: number, extend: boolean, field: Field = sel.field) => {
		const f = clampAddress(focus)
		setSel({ anchor: extend ? sel.anchor : f, focus: f, field: single ? field : 'value' })
		reveal.current = f
	}

	const firstRow = Math.max(0, Math.floor(scrollTop / rowH) - OVERSCAN)
	const lastRow = Math.min(pageRows - 1, Math.ceil((scrollTop + bodyH) / rowH) + OVERSCAN)
	const fetchStart = (pageStart + firstRow) * cols
	const fetchCount = (lastRow - firstRow + 1) * cols
	// Shows the previous cells while the rows scrolled into view (or another format) are loading
	const fetched = useMemoryCells(target, fetchStart, fetchCount, format)
	const loaded = useRef<{ start: number; format: ValueFormat; cells: MemoryCells | null }>({ start: 0, format, cells: null })
	if (fetched !== undefined) loaded.current = { start: fetchStart, format, cells: fetched }
	const { start: cellsStart, format: cellsFormat, cells } = loaded.current

	const selFrom = Math.min(sel.anchor, sel.focus)
	const selTo = Math.max(sel.anchor, sel.focus)
	const selCount = selTo - selFrom + 1

	const focusGrid = () => grid.current?.focus({ preventScroll: true })

	/** ---- Editing */

	/** The loaded cells [start] to [start] + [count] - 1, or null if they aren't all loaded in the current format. */
	const loadedAt = (start: number, count: number): MemoryCells | null => {
		const i = start - cellsStart
		if (!cells || cellsFormat !== format || i < 0 || i + count > cells.values.length) return null
		return {
			values: cells.values.slice(i, i + count),
			comments: cells.comments.slice(i, i + count),
			disassembly: cells.disassembly?.slice(i, i + count) ?? null,
		}
	}

	/** The text of a cell edit still being committed, if it can be shown in [inFormat]. */
	const pendingText = (address: number, field: Field, inFormat: ValueFormat) =>
		pending.filter((p) => p.address === address && p.field === field && (field === 'comment' || p.format === inFormat)).at(-1)?.text

	const startEdit = async (address: number, field: Field, text?: string) => {
		if (!editable) return
		reveal.current = address
		const fmt = format
		const current =
			text ??
			pendingText(address, field, fmt) ??
			((loadedAt(address, 1) ?? (await memoryApi.cells(target, address, 1, fmt)))?.[field === 'comment' ? 'comments' : 'values'][0] ?? '')
		setEditing({ address, field, text: current, format: fmt })
	}

	/** Commits the edited text, showing it until the engine applied it; resolves to the error if the value is invalid. */
	const commit = async (e: Editing): Promise<string> => {
		if (e.field === 'value' && e.text.trim() === '') return ''
		setPending((p) => [...p, e])
		try {
			if (e.field === 'comment') {
				await memoryApi.setComment(target, e.address, e.text)
				return ''
			}
			const error = await memoryApi.setValues(target, e.address, [e.text], e.format)
			if (error) engine.message('error', t('invalidValue'), error)
			return error
		} finally {
			setPending((p) => p.filter((x) => x !== e))
		}
	}

	/** Closes the editor and focuses the grid, without committing on the blur this causes. */
	const closeEditor = () => {
		closing.current = true
		setEditing(null)
		focusGrid()
		closing.current = false
	}

	/** Commits the edit and moves on right away; an invalid value is reopened unless the user has moved on since. */
	const finishEdit = (move: number, e: Editing | null = editing) => {
		if (!e) return
		const next = clampAddress(e.address + move)
		closeEditor()
		setSel({ anchor: next, focus: next, field: e.field })
		reveal.current = next
		void commit(e).then((error) => {
			const { sel, editing } = latest.current
			if (!error || editing || sel.anchor !== next || sel.focus !== next) return
			setSel({ anchor: e.address, focus: e.address, field: e.field })
			reveal.current = e.address
			setEditing({ ...e, invalid: error })
		})
	}

	const setRange = async (from: number, texts: string[]) => {
		const error = await memoryApi.setValues(target, from, texts, format)
		if (error) engine.message('error', t('invalidValue'), error)
		return !error
	}

	/** ---- Keyboard, clipboard */

	const onKeyDown = (e: React.KeyboardEvent) => {
		if (editing) return
		const mod = isMac ? e.metaKey : e.ctrlKey
		const key = e.key.toLowerCase()
		const handled = () => {
			e.preventDefault()
			e.stopPropagation()
		}
		if (mod && (key === 'z' || key === 'y')) {
			handled()
			void memoryApi.undo(target, key === 'y' || e.shiftKey)
			return
		}
		if (mod && key === 'g') {
			handled()
			goToInput.current?.select()
			return
		}
		if (mod && key === 'a') {
			handled()
			setSel({ anchor: 0, focus: maxAddress, field: sel.field })
			return
		}
		if (mod || e.altKey) return
		switch (e.key) {
			case 'ArrowLeft':
			case 'ArrowRight': {
				handled()
				const dir = e.key === 'ArrowLeft' ? -1 : 1
				if (single) select(sel.focus, e.shiftKey, dir < 0 ? 'value' : 'comment')
				else select(sel.focus + dir, e.shiftKey)
				return
			}
			case 'ArrowUp':
			case 'ArrowDown':
				handled()
				select(sel.focus + (e.key === 'ArrowUp' ? -cols : cols), e.shiftKey)
				return
			case 'PageUp':
			case 'PageDown':
				handled()
				select(sel.focus + (e.key === 'PageUp' ? -1 : 1) * visibleRows * cols, e.shiftKey)
				return
			case 'Home':
				handled()
				select(sel.focus - (sel.focus % cols), e.shiftKey)
				return
			case 'End':
				handled()
				select(sel.focus - (sel.focus % cols) + cols - 1, e.shiftKey)
				return
			case 'Enter':
			case 'F2':
				handled()
				void startEdit(sel.focus, sel.field)
				return
			case 'Tab':
				handled()
				select(sel.focus + (e.shiftKey ? -1 : 1), false)
				return
			case 'Delete':
			case 'Backspace':
				handled()
				if (!editable) return
				if (sel.field === 'comment') {
					void memoryApi.clearComments(target, selFrom, selTo)
				} else if (selCount > MAX_COPY) {
					void memoryApi.fill(target, selFrom, selTo, '0', format)
				} else {
					void setRange(selFrom, Array<string>(selCount).fill('0'))
				}
				return
		}
		if (e.key.length === 1 && editable && e.key !== ' ') {
			handled()
			// Typing starts editing the cell, with a digit of the shown format
			if (sel.field === 'value' && !VALUE_CHARS[format].test(e.key)) {
				const cell = grid.current?.querySelector<HTMLElement>('.mem-cell.focus')
				if (cell) flashInvalid(cell)
				return
			}
			void startEdit(sel.focus, sel.field, e.key)
		}
	}

	const onCopy = (e: React.ClipboardEvent) => {
		if (editing) return
		e.preventDefault()
		e.stopPropagation()
		if (selCount > MAX_COPY) {
			engine.message('info', '', t('tooManyToCopy', MAX_COPY))
			return
		}
		const toText = (data: MemoryCells) => {
			const list = sel.field === 'comment' ? data.comments : data.values
			return sel.field === 'comment' || single
				? list.join('\n')
				: list.map((v, i) => v + ((selFrom + i + 1) % cols === 0 ? '\n' : ' ')).join('').trimEnd()
		}
		// Visible cells are copied right away; others are read first and written to the clipboard afterwards
		const data = loadedAt(selFrom, selCount)
		if (data) e.clipboardData.setData('text/plain', toText(data))
		else
			void memoryApi.cells(target, selFrom, selCount, format).then((d) => d && navigator.clipboard.writeText(toText(d)))
	}

	const onPaste = (e: React.ClipboardEvent) => {
		if (editing) return
		e.preventDefault()
		e.stopPropagation()
		if (!editable) return
		const text = e.clipboardData.getData('text/plain')
		if (sel.field === 'comment') {
			void memoryApi.setComments(target, selFrom, text.split(/\r?\n/))
			return
		}
		const tokens = text.split(/[\s,;]+/).filter(Boolean)
		if (tokens.length === 0) return
		const from = selFrom
		void setRange(from, tokens).then((ok) => ok && setSel({ anchor: from, focus: clampAddress(from + tokens.length - 1), field: 'value' }))
	}

	/** ---- Mouse */

	const cellAt = (t: EventTarget): { address: number; field: Field } | null => {
		const el = (t as HTMLElement).closest<HTMLElement>('[data-address]')
		if (!el) return null
		return { address: Number(el.dataset.address), field: (el.dataset.field as Field) ?? 'value' }
	}

	const onMouseDown = (e: React.MouseEvent) => {
		if (e.button !== 0 || (e.target as HTMLElement).tagName === 'INPUT') return
		const cell = cellAt(e.target)
		if (!cell) return
		e.preventDefault()
		// Blurs a cell being edited, which commits it
		focusGrid()
		dragging.current = true
		setSel({ anchor: e.shiftKey ? sel.anchor : cell.address, focus: cell.address, field: cell.field })
	}

	useEffect(() => {
		const up = () => (dragging.current = false)
		window.addEventListener('mouseup', up)
		return () => window.removeEventListener('mouseup', up)
	}, [])

	const onMouseOver = (e: React.MouseEvent) => {
		if (!dragging.current || e.buttons !== 1) return
		const cell = cellAt(e.target)
		if (cell && cell.field === sel.field && cell.address !== sel.focus) setSel({ ...sel, focus: cell.address })
	}

	const onDoubleClick = (e: React.MouseEvent) => {
		const cell = cellAt(e.target)
		if (cell) void startEdit(cell.address, cell.field)
	}

	/** ---- Toolbar actions */

	const doGoTo = () => {
		const address = parseAddress(goTo, addressFormat, maxAddress)
		if (address === null) {
			engine.message('error', '', t('invalidAddress', formatAddress(maxAddress, addressWidth, addressFormat), addressFormat))
			return
		}
		select(address, false, 'value')
		focusGrid()
	}

	const fill = async () => {
		const result = await askFill(info, format, selFrom, selCount > 1 ? selTo : maxAddress)
		if (!result) return
		const error = await memoryApi.fill(target, result.from, result.to, result.value, format)
		if (error) engine.message('error', t('fillFailed'), error)
		else setSel({ anchor: result.from, focus: result.to, field: 'value' })
	}

	const clear = async () => {
		if (!info.editable) return
		// RAM contents can't be restored by undo
		if (info.type === 'ram') {
			const ok = await dialogs.confirm({ title: t('clearMemory'), message: t('clearRamQuestion'), confirmLabel: t('clear'), danger: true })
			if (!ok) return
			await memoryApi.clear(target)
			showToast({ type: 'info', text: t('ramCleared') })
			return
		}
		await memoryApi.clear(target)
		// No undo button: it would undo whatever was changed last by the time it is clicked, not this
		showToast({ type: 'info', text: t('memoryCleared', formatShortcut('Mod+Z')), duration: 6000 })
	}

	const importDump = () => {
		const input = document.createElement('input')
		input.type = 'file'
		input.accept = '.amd,.hex,.raw,.txt,.mem,.dat'
		input.onchange = async () => {
			const file = input.files?.[0]
			if (!file) return
			const error = await memoryApi.importDump(target, await file.text(), file.name)
			if (error) engine.message('error', t('importFailed'), error)
			else engine.message('success', '', t('imported', file.name))
		}
		input.click()
	}

	const exportDump = async (dumpFormat: DumpFormat) => {
		const text = await memoryApi.exportDump(target, dumpFormat)
		const fileName = `${fileNameOf(info.title, 'memory')}.${dumpFormat}`
		download(fileName, text, 'text/plain')
		engine.message('success', '', t('exported', fileName))
	}

	const exportEntries = (): MenuEntry[] => [
		{ label: t('exportAmd'), onSelect: () => void exportDump('amd') },
		{ label: t('exportRaw'), onSelect: () => void exportDump('raw') },
		{ label: t('exportHex'), onSelect: () => void exportDump('hex') },
	]

	const overflowEntries = (): MenuEntry[] => [
		...(info.simulating
			? ([
					{
						label: t('goToCurrent'),
						icon: <Locate size={14} />,
						disabled: current < 0,
						onSelect: () => {
							select(current, false, 'value')
							focusGrid()
						},
					},
					'separator',
				] as MenuEntry[])
			: []),
		{ label: t('fillEntry'), icon: <PaintBucket size={14} />, disabled: !editable, onSelect: () => void fill() },
		{ label: t('clear'), icon: <Eraser size={14} />, disabled: !editable, onSelect: () => void clear() },
		'separator',
		{ label: t('importEntry'), icon: <Upload size={14} />, disabled: !editable, onSelect: importDump },
	]

	const collapseActions = toolbarWidth < (info.simulating ? 820 : 760)

	/** ---- Rendering */

	const radix = { hex: 16, dec: 10, oct: 8, bin: 2 }[addressFormat]
	const valueCh = Math.max(valueChars(dataWidth, format), single ? 5 : 2)
	const addressCh = Math.max(valueChars(addressWidth, addressFormat), 7)
	const cellCh = valueCh + 2
	const columnsTemplate = single
		? `${addressCh + 3}ch ${Math.max(cellCh + 1, 8)}ch ${cells?.disassembly ? 'minmax(18ch, 28ch) ' : ''}minmax(24ch, 1fr)`
		: `${addressCh + 3}ch repeat(${cols}, ${cellCh}ch) 1fr`
	const current = info.currentAddress

	const rows: ReactNode[] = []
	if (cells) {
		for (let r = firstRow; r <= lastRow; r++) {
			const rowAddress = (pageStart + r) * cols
			const items: ReactNode[] = []
			for (let c = 0; c < cols; c++) {
				const address = rowAddress + c
				if (address > maxAddress) {
					items.push(<div key={c} className="mem-cell void" role="gridcell" />)
					continue
				}
				items.push(renderCell(address, 'value', cells.values[address - cellsStart] ?? '', c))
			}
			if (single) {
				const i = rowAddress - cellsStart
				if (cells.disassembly) items.push(<div key="dis" className="mem-cell mem-dis" role="gridcell">{cells.disassembly[i]}</div>)
				items.push(renderCell(rowAddress, 'comment', cells.comments[i] ?? '', 'comment'))
			} else {
				items.push(<div key="fill" role="presentation" />)
			}
			rows.push(
				<div key={rowAddress} className="mem-row" role="row" style={{ top: r * rowH, height: rowH, gridTemplateColumns: columnsTemplate }}>
					<div className="mem-address" role="rowheader">{formatAddress(rowAddress, addressWidth, addressFormat)}</div>
					{items}
				</div>,
			)
		}
	}

	function renderCell(address: number, field: Field, loadedText: string, key: string | number) {
		const text = pendingText(address, field, cellsFormat) ?? loadedText
		const isEditing = editing?.address === address && editing.field === field
		const selected = field === sel.field && address >= selFrom && address <= selTo
		const className = [
			'mem-cell',
			field === 'comment' ? 'mem-comment' : 'mem-value',
			selected ? 'selected' : '',
			selected && address === sel.focus ? 'focus' : '',
			field === 'value' && address === current ? 'current' : '',
			field === 'value' && /^0+$/.test(text) ? 'zero' : '',
		].join(' ')
		return (
			<div key={key} className={className} data-address={address} data-field={field} role="gridcell" aria-selected={selected}>
				{isEditing ? (
					<input
						className={`mem-input${editing.invalid ? ' invalid' : ''}`}
						autoFocus
						spellCheck={false}
						aria-invalid={!!editing.invalid || undefined}
						aria-describedby={editing.invalid ? 'mem-cell-error' : undefined}
						value={editing.text}
						onFocus={(e) => (editing.text.length > 1 ? e.target.select() : undefined)}
						onChange={(e) => {
							const text = e.target.value
							if (field === 'comment') return setEditing({ ...editing, text })
							// Like a hex editor: digits of other formats are refused, and a full value moves on to the next cell
							if (!VALUE_CHARS[editing.format].test(text.trim())) return flashInvalid(e.target)
							const next = { ...editing, text, invalid: undefined }
							const full = editing.format !== 'dec' && text.length > editing.text.length && text.length >= valueChars(dataWidth, editing.format)
							if (full && e.target.selectionStart === text.length) finishEdit(1, next)
							else setEditing(next)
						}}
						onBlur={() => {
							if (closing.current) return
							void commit(editing)
							setEditing(null)
						}}
						onKeyDown={(e) => {
							e.stopPropagation()
							if (e.key === 'Enter' || e.key === 'Tab') {
								e.preventDefault()
								finishEdit(e.shiftKey ? -1 : 1)
							} else if (e.key === 'Escape') {
								e.preventDefault()
								closeEditor()
							}
						}}
					/>
				) : (
					text
				)}
				{isEditing && editing.invalid && (
					<span id="mem-cell-error" className="sr-only">
						{editing.invalid}
					</span>
				)}
			</div>
		)
	}

	const header = single ? (
		<>
			<div className="mem-address" role="columnheader">{t('address')}</div>
			<div className="mem-head-cell" role="columnheader">{t('value')}</div>
			{cells?.disassembly && <div className="mem-head-cell left" role="columnheader">{t('disassembly')}</div>}
			<div className="mem-head-cell left" role="columnheader">{t('comment')}</div>
		</>
	) : (
		<>
			<div className="mem-address" role="columnheader">{t('address')}</div>
			{Array.from({ length: cols }, (_, c) => (
				<div key={c} className="mem-head-cell" role="columnheader">
					{c.toString(radix).toUpperCase()}
				</div>
			))}
			<div role="presentation" />
		</>
	)

	const selectionText =
		selCount > 1
			? t('selectedRange', formatAddress(selFrom, addressWidth, addressFormat), formatAddress(selTo, addressWidth, addressFormat), selCount)
			: t('addressAt', formatAddress(sel.focus, addressWidth, addressFormat))
	// A RAM outside the simulation is explained by the notice above the cells
	const readOnlyText = editable || (!info.simulating && info.type === 'ram')
		? null
		: info.simulating
			? t('readOnlyWhileSimulating')
			: t('readOnly')

	return (
		<div ref={viewRef} className="memory-view">
			<div className="mem-toolbar">
				<span className="mem-toolbar-label" id={perRowId} title={t('cellsPerRow')}>
					{t('perRow')}
				</span>
				<div className="segmented small" role="radiogroup" aria-labelledby={perRowId}>
					{LAYOUTS.map((n) => (
						<button
							key={n}
							type="button"
							className={n === cols ? 'selected' : ''}
							aria-pressed={n === cols}
							title={n === 1 ? t('oneCellPerRow') : t('nCellsPerRow', n)}
							onClick={() => {
								setLayout(n)
								focusGrid()
							}}
						>
							{n === 1 ? t('list') : n}
						</button>
					))}
				</div>
				<div className="segmented small" role="radiogroup" aria-label={t('numberFormat')}>
					{FORMATS.map((f) => (
						<button key={f} type="button" className={f === format ? 'selected' : ''} aria-pressed={f === format} onClick={() => {
							setFormat(f)
							focusGrid()
						}}>
							{t('formatLabel', f)}
						</button>
					))}
				</div>
				<form
					className="mem-goto"
					onSubmit={(e) => {
						e.preventDefault()
						doGoTo()
					}}
				>
					<input
						ref={goToInput}
						className="input"
						value={goTo}
						placeholder={t('addressPlaceholder', addressFormat)}
						aria-label={t('goToAddress', addressFormat)}
						title={t('goToTitle', addressFormat, format, `${isMac ? '⌘' : 'Ctrl+'}G`)}
						onChange={(e) => setGoTo(e.target.value)}
						onKeyDown={(e) => e.key === 'Escape' && (e.stopPropagation(), focusGrid())}
					/>
				</form>
				{!collapseActions && info.simulating && (
					<button
						type="button"
						className="btn btn-sm"
						disabled={current < 0}
						title={t('currentTitle')}
						onClick={() => {
							select(current, false, 'value')
							focusGrid()
						}}
					>
						<Locate size={14} /> {t('current')}
					</button>
				)}
				<span className="mem-spacer" />
				{!collapseActions ? (
					<>
						<button type="button" className="btn btn-sm" disabled={!editable} onClick={() => void fill()} title={t('fillTitle')}>
							<PaintBucket size={14} /> {t('fillEntry')}
						</button>
						<button type="button" className="btn btn-sm" disabled={!editable} onClick={() => void clear()} title={t('clearTitle')}>
							<Eraser size={14} /> {t('clear')}
						</button>
						<button type="button" className="btn btn-sm" disabled={!editable} onClick={importDump} title={t('importTitle')}>
							<Upload size={14} /> {t('importEntry')}
						</button>
					</>
				) : (
					<MenuButton
						entries={overflowEntries}
						className="btn btn-sm mem-overflow-btn"
						title={t('overflowTitle')}
						ariaLabel={t('moreActions')}
						align="right"
					>
						<MoreHorizontal size={14} />
					</MenuButton>
				)}
				<MenuButton
					entries={exportEntries}
					className="btn btn-sm mem-export-btn"
					title={t('exportTitle')}
					ariaLabel={t('exportMemory')}
					align="right"
				>
					<Download size={14} /> {t('export')} <ChevronDown size={13} />
				</MenuButton>
			</div>
			{notice}
			<div ref={scroller} className="mem-scroller" onScroll={(e) => setScrollTop(e.currentTarget.scrollTop)}>
				<div
					ref={grid}
					className={`mem-grid${single ? ' single' : ''}${editable ? '' : ' readonly'}`}
					tabIndex={0}
					role="grid"
					aria-label={t('memoryCells')}
					aria-readonly={!editable}
					onKeyDown={onKeyDown}
					onCopy={onCopy}
					onPaste={onPaste}
					onMouseDown={onMouseDown}
					onMouseOver={onMouseOver}
					onDoubleClick={onDoubleClick}
				>
					<div className="mem-head" role="row" style={{ gridTemplateColumns: columnsTemplate }}>
						{header}
					</div>
					<div className="mem-body" role="rowgroup" style={{ height: pageRows * rowH }}>
						{rows}
					</div>
				</div>
			</div>
			<div className="mem-status">
				<span className="mem-status-text">{selectionText}</span>
				{pages > 1 && (
					<span className="mem-pager">
						<button type="button" className="icon-btn small" disabled={page === 0} onClick={() => setPage(page - 1)} aria-label={t('previousPage')}>
							<ChevronLeft size={14} />
						</button>
						{formatAddress(pageStart * cols, addressWidth, addressFormat)}–{formatAddress(Math.min(maxAddress, (pageStart + pageRows) * cols - 1), addressWidth, addressFormat)}
						<button type="button" className="icon-btn small" disabled={page >= pages - 1} onClick={() => setPage(page + 1)} aria-label={t('nextPage')}>
							<ChevronRight size={14} />
						</button>
					</span>
				)}
				<span className="mem-spacer" />
				{readOnlyText && <span className="mem-status-text">{readOnlyText}</span>}
				<span className="mem-status-text">
					{t('size', maxAddress + 1, dataWidth)}
				</span>
			</div>
		</div>
	)
}

/** Briefly marks [el] (a cell or its editor) as refusing a typed character. */
function flashInvalid(el: HTMLElement) {
	el.classList.remove('refused')
	void el.offsetWidth // restarts the animation
	el.classList.add('refused')
}

/** Binary addresses would be unreadably long, so they are shown in hex like in most hex editors. */
const addressFormatFor = (format: ValueFormat): ValueFormat => (format === 'bin' ? 'hex' : format)

/** Asks for the range and value to fill. */
function askFill(info: MemoryInfo, format: ValueFormat, from: number, to: number) {
	return dialogs.custom<{ from: number; to: number; value: string }>((done) => (
		<FillDialog info={info} format={format} from={from} to={to} done={done} />
	))
}

function FillDialog({
	info,
	format,
	from,
	to,
	done,
}: {
	info: MemoryInfo
	format: ValueFormat
	from: number
	to: number
	done: (value: { from: number; to: number; value: string } | null) => void
}) {
	const addressFormat = addressFormatFor(format)
	const fmt = (a: number) => formatAddress(a, info.addressWidth, addressFormat)
	const [start, setStart] = useState(fmt(from))
	const [end, setEnd] = useState(fmt(to))
	const [value, setValue] = useState('0')
	const a = parseAddress(start, addressFormat, info.maxAddress)
	const b = parseAddress(end, addressFormat, info.maxAddress)
	const error = a === null || b === null ? t('enterValidAddresses') : a > b ? t('firstAfterLast') : null
	return (
		<DialogFrame title={t('fillCells')} onCancel={() => done(null)}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					if (!error && a !== null && b !== null) done({ from: a, to: b, value })
				}}
			>
				<div className="dialog-body mem-fill">
					<label className="field">
						<span className="field-label">{t('fromAddress')}</span>
						<input className="input mono" value={start} onChange={(e) => setStart(e.target.value)} />
					</label>
					<label className="field">
						<span className="field-label">{t('toAddress')}</span>
						<input className="input mono" value={end} onChange={(e) => setEnd(e.target.value)} />
					</label>
					<label className="field">
						<span className="field-label">{t('valueIn', format)}</span>
						<input className="input mono" value={value} autoFocus onFocus={(e) => e.target.select()} onChange={(e) => setValue(e.target.value)} />
					</label>
					{error && <div className="field-error">{error}</div>}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={() => done(null)}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary" disabled={!!error}>
						{t('fill')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}
