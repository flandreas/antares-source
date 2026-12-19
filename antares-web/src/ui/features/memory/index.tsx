// Memory items and the contents of RAM/ROM/lookup table components.
import { useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react'
import { ExternalLink, MemoryStick, TableProperties, X } from 'lucide-react'
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { itemNames } from '../../projectActions'
import { useEngineVersion, useStoredState } from '../../hooks'
import {
	canvasOverlays,
	documentEditors,
	documentInspectors,
	lazyComponent,
	newItemActions,
	register,
	type DocumentEditorProps,
} from '../registry'
import { memoryApi, useMemoryInfo, type MemoryInfo } from './api'
import { useBottomPanel } from '../analysis/store'
import { sessionQuery } from '../help/sessionQuery'
import { focusActiveCanvas, type MenuEntry } from '../../Menu'
import { locale } from '../../../i18n'
import { t } from '../../../i18n/en/memory'
import './memory.css'

const MemoryView = lazyComponent(() => import('./MemoryView').then((m) => m.MemoryView))

/** Address widths offered for new memory items in the browser (up to 16M cells). */
const MAX_ADDRESS_WIDTH = 24
const ADDRESS_WIDTHS = Array.from({ length: MAX_ADDRESS_WIDTH }, (_, i) => i + 1)
const DATA_WIDTHS = Array.from({ length: 64 }, (_, i) => i + 1)

/** Thresholds above which creating or expanding a memory requires explicit confirmation. */
const LARGE_ADDRESS_WIDTH = 20
const LARGE_MEMORY_BYTES = 4 * 1024 * 1024

function isLargeMemory(addressWidth: number, dataWidth: number): boolean {
	const cells = 2 ** addressWidth
	return addressWidth >= LARGE_ADDRESS_WIDTH || (cells * dataWidth) / 8 >= LARGE_MEMORY_BYTES
}

/** Describes a memory size, e.g. "256 cells × 8 bit (256 bytes)". */
function capacity(addressWidth: number, dataWidth: number): string {
	const cells = 2 ** addressWidth
	const bytes = (cells * dataWidth) / 8
	const units = ['bytes', 'KiB', 'MiB', 'GiB', 'TiB'] as const
	let size = bytes
	let unit = 0
	while (size >= 1024 && unit < units.length - 1) {
		size /= 1024
		unit++
	}
	const sizeText = new Intl.NumberFormat(locale, { maximumFractionDigits: 1 }).format(size)
	return t('capacity', cells, dataWidth, sizeText, units[unit])
}

/** [text] with the first occurrence of each of [parts] (in order) wrapped in [Tag], e.g. values shown in bold. */
function emphasize(text: string, parts: string[], Tag: 'strong' | 'em' = 'strong'): ReactNode {
	const nodes: ReactNode[] = []
	let rest = text
	parts.forEach((part, i) => {
		const at = rest.indexOf(part)
		if (at < 0) return
		nodes.push(rest.slice(0, at), <Tag key={i}>{part}</Tag>)
		rest = rest.slice(at + part.length)
	})
	nodes.push(rest)
	return <>{nodes}</>
}

function WidthSelect({ value, widths, onChange, label }: { value: number; widths: number[]; onChange: (w: number) => void; label: string }) {
	const options = widths.includes(value) ? widths : [...widths, value]
	return (
		<select className="input select" aria-label={label} value={value} onChange={(e) => onChange(Number(e.target.value))}>
			{options.map((w) => (
				<option key={w} value={w}>
					{t('bits', w)}
				</option>
			))}
		</select>
	)
}

/** Asks for name and widths of a new memory item (desktop: NewMemoryStorablePanel). */
async function newMemory() {
	const names = itemNames('memory')
	let base = t('defaultName')
	for (let i = 2; names.includes(base); i++) base = t('numberedName', i)
	const result = await dialogs.custom<{ name: string; addressWidth: number; dataWidth: number }>((done) => (
		<NewMemoryDialog initial={base} names={names} done={done} />
	))
	if (result) await memoryApi.create(result.name, result.addressWidth, result.dataWidth)
}

function NewMemoryDialog({
	initial,
	names,
	done,
}: {
	initial: string
	names: string[]
	done: (v: { name: string; addressWidth: number; dataWidth: number } | null) => void
}) {
	const [name, setName] = useState(initial)
	const [addressWidth, setAddressWidth] = useState(8)
	const [dataWidth, setDataWidth] = useState(8)
	const [confirmedLarge, setConfirmedLarge] = useState(false)
	const [touched, setTouched] = useState(false)
	const large = isLargeMemory(addressWidth, dataWidth)
	const error = !name.trim() ? t('enterName') : names.includes(name.trim()) ? t('nameExists') : null
	return (
		<DialogFrame title={t('newMemory')} onCancel={() => done(null)}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					setTouched(true)
					if (!error && (!large || confirmedLarge)) done({ name: name.trim(), addressWidth, dataWidth })
				}}
			>
				<div className="dialog-body mem-new">
					<label className="field">
						<span className="field-label">{t('name')}</span>
						<input className="input" value={name} autoFocus onFocus={(e) => e.target.select()} onChange={(e) => setName(e.target.value)} />
					</label>
					<div className="mem-new-widths">
						<label className="field">
							<span className="field-label">{t('addressWidth')}</span>
							<WidthSelect
								label={t('addressWidth')}
								value={addressWidth}
								widths={ADDRESS_WIDTHS}
								onChange={(w) => {
									setAddressWidth(w)
									setConfirmedLarge(false)
								}}
							/>
						</label>
						<label className="field">
							<span className="field-label">{t('dataWidth')}</span>
							<WidthSelect
								label={t('dataWidth')}
								value={dataWidth}
								widths={DATA_WIDTHS}
								onChange={(w) => {
									setDataWidth(w)
									setConfirmedLarge(false)
								}}
							/>
						</label>
					</div>
					<div className="mem-capacity">{capacity(addressWidth, dataWidth)}</div>
					{large && (
						<div className="mem-warning" role="alert">
							<strong>{t('largeMemory')}</strong>
							<span>{t('largeMemoryWarning', capacity(addressWidth, dataWidth))}</span>
							<label className="mem-warning-confirm">
								<input type="checkbox" checked={confirmedLarge} onChange={(e) => setConfirmedLarge(e.target.checked)} />
								<span>{t('createLargeAnyway')}</span>
							</label>
						</div>
					)}
					{touched && error && <div className="field-error">{error}</div>}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={() => done(null)}>
						{t('cancel')}
					</button>
					<button type="submit" className="btn btn-primary" disabled={large && !confirmedLarge}>
						{t('createMemory')}
					</button>
				</div>
			</form>
		</DialogFrame>
	)
}

/** The open memory item, shown in the main area. */
function MemoryDocument() {
	return <MemoryView target="document" />
}

/** Name and widths of the open memory item (desktop: MemoryStorableBeanInfo). */
function MemoryInspector() {
	const version = useEngineVersion()
	const info = useMemoryInfo('document')
	const [name, setName] = useState(info?.title ?? '')
	useEffect(() => setName(info?.title ?? ''), [info?.title, version])
	if (!info) return null
	const editable = info.editable
	const commitName = () => {
		const trimmed = name.trim()
		if (!trimmed || trimmed === info.title) setName(info.title)
		else if (itemNames('memory').includes(trimmed)) {
			engine.message('error', '', t('nameExists'))
			setName(info.title)
		} else void memoryApi.setName(trimmed)
	}
	const changeAddressWidth = async (w: number) => {
		if (w < info.addressWidth) {
			const oldCells = 2 ** info.addressWidth
			const newCells = 2 ** w
			const from = t('bits', info.addressWidth)
			const to = t('bits', w)
			const ok = await dialogs.confirm({
				title: t('shrinkAddressTitle'),
				message: emphasize(t('shrinkAddressMessage', from, oldCells, to, newCells), [from, to]),
				confirmLabel: t('shrink'),
				danger: true,
			})
			if (!ok) return
		} else if (w > info.addressWidth && isLargeMemory(w, info.dataWidth)) {
			const to = t('bits', w)
			const ok = await dialogs.confirm({
				title: t('largeTitle'),
				message: emphasize(t('growAddressMessage', to, capacity(w, info.dataWidth)), [to]),
				confirmLabel: t('increaseSize'),
			})
			if (!ok) return
		}
		await memoryApi.setAddressWidth(w)
	}

	const changeDataWidth = async (w: number) => {
		if (w < info.dataWidth) {
			const from = t('bits', info.dataWidth)
			const to = t('bits', w)
			const ok = await dialogs.confirm({
				title: t('shrinkDataTitle'),
				message: emphasize(t('shrinkDataMessage', from, to, info.dataWidth - w), [from, to]),
				confirmLabel: t('shrink'),
				danger: true,
			})
			if (!ok) return
		} else if (w > info.dataWidth && !isLargeMemory(info.addressWidth, info.dataWidth) && isLargeMemory(info.addressWidth, w)) {
			const to = t('bits', w)
			const ok = await dialogs.confirm({
				title: t('largeTitle'),
				message: emphasize(t('growDataMessage', to, capacity(info.addressWidth, w)), [to]),
				confirmLabel: t('increaseSize'),
			})
			if (!ok) return
		}
		await memoryApi.setDataWidth(w)
	}

	return (
		<>
			<section className="prop-group">
				<h3>{t('memory')}</h3>
				<div className="prop-row">
					<label className="prop-label" htmlFor="mem-name">
						{t('name')}
					</label>
					<div className="prop-control">
						<input
							id="mem-name"
							className="input"
							value={name}
							readOnly={!editable}
							onChange={(e) => setName(e.target.value)}
							onBlur={commitName}
							onKeyDown={(e) => e.key === 'Enter' && e.currentTarget.blur()}
						/>
					</div>
				</div>
				<div className="prop-row">
					<span className="prop-label">{t('addressWidth')}</span>
					<div className="prop-control">
						{editable ? (
							<WidthSelect label={t('addressWidth')} value={info.addressWidth} widths={ADDRESS_WIDTHS} onChange={(w) => void changeAddressWidth(w)} />
						) : (
							<span className="prop-static">{t('bits', info.addressWidth)}</span>
						)}
					</div>
				</div>
				<div className="prop-row">
					<span className="prop-label">{t('dataWidth')}</span>
					<div className="prop-control">
						{editable ? (
							<WidthSelect label={t('dataWidth')} value={info.dataWidth} widths={DATA_WIDTHS} onChange={(w) => void changeDataWidth(w)} />
						) : (
							<span className="prop-static">{t('bits', info.dataWidth)}</span>
						)}
					</div>
				</div>
				<div className="prop-row">
					<span className="prop-label">{t('size')}</span>
					<span className="prop-static">{capacity(info.addressWidth, info.dataWidth)}</span>
				</div>
			</section>
			<section className="prop-group">
				<div className="hint subtle">{emphasize(t('romHint', t('referencedContents')), [t('referencedContents')], 'em')}</div>
			</section>
		</>
	)
}

const typeLabel = (type: MemoryInfo['type']) =>
	({ memory: t('typeMemory'), rom: t('typeRom'), ram: t('typeRam'), lookupTable: t('typeLookupTable') })[type]

/** Notes about where the contents come from, shown above the cells. */
function contentsNotice(info: MemoryInfo, onClose: () => void) {
	if (info.type === 'ram' && !info.simulating) {
		return <div className="mem-notice">{info.stored ? t('ramStored') : t('ramNotSimulating')}</div>
	}
	if (info.linkedMemory) {
		const linked = info.linkedMemory
		return (
			<div className="mem-notice">
				<span>{emphasize(t('loadedFrom', linked.name), [linked.name])}</span>
				{!info.simulating && (
					<button
						type="button"
						className="btn btn-sm btn-ghost"
						onClick={() => {
							onClose()
							engine.openItem(linked.uuid)
						}}
					>
						<ExternalLink size={14} /> {t('openMemory')}
					</button>
				)}
			</div>
		)
	}
	return null
}

/**
 * The contents of a RAM, ROM or lookup table, opened by double-clicking it (desktop: a docked
 * AddressableContentGraphDesktopItemSwing). Docked at the bottom of the canvas and not modal, so the circuit can be
 * used and simulated while the contents update live.
 */
function MemoryContentsPanel({ state }: DocumentEditorProps) {
	const open = state.dialog?.kind === 'memoryContents'
	// The component is only on the circuit: the panel closes with the symbol view or a document
	const away = state.view !== 'circuit' || !!state.document
	useEffect(() => {
		if (open && away) engine.closeDialog()
	}, [open, away])
	return open && !away ? <MemoryContentsDock /> : null
}

/** Smallest dock height, and the canvas height kept free above it (sim bar and a view of the circuit). */
const DOCK_MIN = 160
const DOCK_RESERVED = 200
/** Height of the Issues/Probe log panel when it is open above the dock. */
const ISSUES_PANEL = 240

function MemoryContentsDock() {
	const info = useMemoryInfo('dialog')
	// The focus goes back to the circuit, not to the page (the dock's controls go away)
	const close = () => {
		engine.closeDialog()
		focusActiveCanvas()
	}
	const [height, setHeight] = useStoredState('antares.memory.dockHeight', 320)
	const ref = useRef<HTMLElement>(null)
	// The stored height, limited to the canvas area (also after the window shrinks), with room for the Issues panel
	const [areaHeight, setAreaHeight] = useState(0)
	useLayoutEffect(() => {
		const area = ref.current?.parentElement
		if (!area) return
		const observer = new ResizeObserver(() => setAreaHeight(area.clientHeight))
		observer.observe(area)
		return () => observer.disconnect()
	}, [!!info])
	const bottomPanelOpen = !!useBottomPanel()
	const maxHeight = Math.max(DOCK_MIN, areaHeight - DOCK_RESERVED - (bottomPanelOpen ? ISSUES_PANEL : 0))
	const shown = areaHeight ? Math.min(height, maxHeight) : height
	// Lifts the canvas controls at the bottom (e.g. zoom) above the panel
	useLayoutEffect(() => {
		const area = ref.current?.parentElement
		area?.style.setProperty('--memory-dock-height', `${shown}px`)
		return () => {
			area?.style.removeProperty('--memory-dock-height')
		}
	}, [shown, !!info])
	// Close when the component no longer exists, e.g. after deleting it or opening another circuit
	useEffect(() => {
		if (info === null) close()
	}, [info === null])
	// Scroll the (selected) component above the panel when it opens
	const shownRef = useRef(shown)
	shownRef.current = shown
	useEffect(() => {
		if (info) void revealAbove(ref.current, shownRef.current)
	}, [!!info])
	if (!info) return null
	const kind = typeLabel(info.type)

	// Drag the top edge to resize, between a toolbar's height and most of the canvas
	const startResize = (e: React.PointerEvent<HTMLDivElement>) => {
		e.preventDefault()
		const startY = e.clientY
		const startHeight = shown
		const move = (m: PointerEvent) => setHeight(Math.round(Math.max(DOCK_MIN, Math.min(maxHeight, startHeight + startY - m.clientY))))
		const up = () => {
			window.removeEventListener('pointermove', move)
			window.removeEventListener('pointerup', up)
		}
		window.addEventListener('pointermove', move)
		window.addEventListener('pointerup', up)
	}

	return (
		<section
			ref={ref}
			className="memory-dock"
			style={{ height: shown }}
			aria-label={info.title}
			// Keys and clipboard events inside belong to the memory, not to the circuit's shortcuts. Escape closes the
			// panel, unless a field inside handled it (e.g. cancelling a cell edit)
			onKeyDown={(e) => {
				e.stopPropagation()
				if (e.key === 'Escape' && !e.defaultPrevented) close()
			}}
			onCopy={(e) => e.stopPropagation()}
			onCut={(e) => e.stopPropagation()}
			onPaste={(e) => e.stopPropagation()}
			onContextMenu={(e) => e.stopPropagation()}
		>
			<div className="memory-dock-resize" role="separator" aria-orientation="horizontal" aria-label={t('resize')} onPointerDown={startResize} />
			<div className="memory-dock-header">
				<h2 className="truncate">
					{!info.title.startsWith(kind) && <span className="mem-dialog-kind">{kind}</span>}
					{info.title}
				</h2>
				<button type="button" className="icon-btn small" onClick={close} aria-label={t('close')} title={t('closeTitle')}>
					<X size={15} />
				</button>
			</div>
			<MemoryView target="dialog" notice={(i) => contentsNotice(i, close)} />
		</section>
	)
}

/** Pans the canvas so the selected component (the memory) isn't hidden under a dock [dockHeight] high. */
async function revealAbove(dock: HTMLElement | null, dockHeight: number) {
	const canvas = dock?.parentElement?.querySelector<HTMLCanvasElement>('canvas.editor-canvas:not(.hidden)')
	// While simulating, the memory opened from its context menu isn't selected: the point it was opened at stands for it
	const at = openedAt
	openedAt = null
	const selected = JSON.parse(await engine.api.selectionBounds()) as { x: number; y: number; width: number; height: number } | null
	const bounds = selected ?? (at && { x: at.x - 40, y: at.y - 40, width: 80, height: 80 })
	if (!canvas || !bounds) return
	const margin = 24
	// The zoom controls sit above the dock; on narrow screens they would cover the memory
	let free = canvas.clientHeight - dockHeight
	const pill = canvas.parentElement?.querySelector('.zoom-controls')?.getBoundingClientRect()
	const c = canvas.getBoundingClientRect()
	if (pill && pill.left - c.left < bounds.x + bounds.width) free = Math.min(free, pill.top - c.top)
	const hidden = bounds.y + bounds.height - (free - margin)
	// Up by what is hidden, but not so far that its top leaves the view (sim bar included)
	const dy = Math.min(hidden, bounds.y - 72)
	if (hidden > 0 && dy > 0) engine.api.panBy(0, -dy)
}

const canOpenSelected = sessionQuery<boolean>('memory.canOpenSelected')

/** "Edit contents…" for a selected RAM, ROM or lookup table, which double-clicking also opens. */
export function memoryMenuEntries(): MenuEntry[] {
	if (!canOpenSelected()) return []
	return [{ label: t('editContents'), icon: <TableProperties size={15} />, onSelect: () => void engine.api.memory.openSelected() }]
}

/** "Edit contents…" for the RAM, ROM or lookup table at ([x], [y]) on the canvas while simulating. */
export function memoryContentsEntryAt(x: number, y: number): MenuEntry {
	const onSelect = () => {
		openedAt = { x, y }
		void engine.api.openContentsAt(x, y)
	}
	return { label: t('editContents'), icon: <TableProperties size={15} />, onSelect }
}

/** Where on the canvas (CSS pixels) the memory contents were last opened from a context menu, see [revealAbove]. */
let openedAt: { x: number; y: number } | null = null

// Keyed by the action's code, not its label, which is looked up when shown
register(newItemActions, (a) => a.id, {
	id: 'memory',
	get label() {
		return t('newMemoryAction')
	},
	icon: <MemoryStick size={15} />,
	run: newMemory,
})
documentEditors.memory = MemoryDocument
documentInspectors.memory = MemoryInspector
register(canvasOverlays, (o) => o.id, { id: 'memoryContents', component: MemoryContentsPanel })
