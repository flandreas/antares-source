// Memory items and the contents of RAM/ROM/lookup table components.
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { ExternalLink, MemoryStick, X } from 'lucide-react'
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
	const units = ['bytes', 'KiB', 'MiB', 'GiB', 'TiB']
	let size = bytes
	let unit = 0
	while (size >= 1024 && unit < units.length - 1) {
		size /= 1024
		unit++
	}
	return `${cells.toLocaleString()} cells × ${dataWidth} bit (${Number.isInteger(size) ? size : size.toFixed(1)} ${units[unit]})`
}

function WidthSelect({ value, widths, onChange, label }: { value: number; widths: number[]; onChange: (w: number) => void; label: string }) {
	const options = widths.includes(value) ? widths : [...widths, value]
	return (
		<select className="input select" aria-label={label} value={value} onChange={(e) => onChange(Number(e.target.value))}>
			{options.map((w) => (
				<option key={w} value={w}>
					{w} {w === 1 ? 'bit' : 'bits'}
				</option>
			))}
		</select>
	)
}

/** Asks for name and widths of a new memory item (desktop: NewMemoryStorablePanel). */
async function newMemory() {
	const names = itemNames('memory')
	let base = 'Memory'
	for (let i = 2; names.includes(base); i++) base = `Memory ${i}`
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
	const error = !name.trim() ? 'Please enter a name.' : names.includes(name.trim()) ? 'An item with this name already exists.' : null
	return (
		<DialogFrame title="New memory" onCancel={() => done(null)}>
			<form
				onSubmit={(e) => {
					e.preventDefault()
					setTouched(true)
					if (!error && (!large || confirmedLarge)) done({ name: name.trim(), addressWidth, dataWidth })
				}}
			>
				<div className="dialog-body mem-new">
					<label className="field">
						<span className="field-label">Name</span>
						<input className="input" value={name} autoFocus onFocus={(e) => e.target.select()} onChange={(e) => setName(e.target.value)} />
					</label>
					<div className="mem-new-widths">
						<label className="field">
							<span className="field-label">Address width</span>
							<WidthSelect
								label="Address width"
								value={addressWidth}
								widths={ADDRESS_WIDTHS}
								onChange={(w) => {
									setAddressWidth(w)
									setConfirmedLarge(false)
								}}
							/>
						</label>
						<label className="field">
							<span className="field-label">Data width</span>
							<WidthSelect
								label="Data width"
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
							<strong>Large memory</strong>
							<span>
								This size uses {capacity(addressWidth, dataWidth)} and may slow down the browser or exceed storage limits.
							</span>
							<label className="mem-warning-confirm">
								<input type="checkbox" checked={confirmedLarge} onChange={(e) => setConfirmedLarge(e.target.checked)} />
								<span>Create this large memory anyway</span>
							</label>
						</div>
					)}
					{touched && error && <div className="field-error">{error}</div>}
				</div>
				<div className="dialog-actions">
					<button type="button" className="btn" onClick={() => done(null)}>
						Cancel
					</button>
					<button type="submit" className="btn btn-primary" disabled={large && !confirmedLarge}>
						Create memory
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
			engine.message('error', '', 'An item with this name already exists.')
			setName(info.title)
		} else void memoryApi.setName(trimmed)
	}
	const changeAddressWidth = async (w: number) => {
		if (w < info.addressWidth) {
			const oldCells = 2 ** info.addressWidth
			const newCells = 2 ** w
			const ok = await dialogs.confirm({
				title: 'Shrink address width?',
				message: (
					<>
						Reducing the address width from <strong>{info.addressWidth} bits</strong> ({oldCells.toLocaleString()} cells)
						to <strong>{w} {w === 1 ? 'bit' : 'bits'}</strong> ({newCells.toLocaleString()} {newCells === 1 ? 'cell' : 'cells'})
						will discard all cells at addresses above {(newCells - 1).toLocaleString()}.
					</>
				),
				confirmLabel: 'Shrink',
				danger: true,
			})
			if (!ok) return
		} else if (w > info.addressWidth && isLargeMemory(w, info.dataWidth)) {
			const ok = await dialogs.confirm({
				title: 'Create a large memory?',
				message: (
					<>
						Increasing the address width to <strong>{w} bits</strong> allocates {capacity(w, info.dataWidth)}, which may
						slow down the browser or exceed storage limits.
					</>
				),
				confirmLabel: 'Increase size',
			})
			if (!ok) return
		}
		await memoryApi.setAddressWidth(w)
	}

	const changeDataWidth = async (w: number) => {
		if (w < info.dataWidth) {
			const ok = await dialogs.confirm({
				title: 'Shrink data width?',
				message: (
					<>
						Reducing the data width from <strong>{info.dataWidth} bits</strong> to{' '}
						<strong>{w} {w === 1 ? 'bit' : 'bits'}</strong> will cut off the upper {info.dataWidth - w}{' '}
						{info.dataWidth - w === 1 ? 'bit' : 'bits'} of every cell value.
					</>
				),
				confirmLabel: 'Shrink',
				danger: true,
			})
			if (!ok) return
		} else if (w > info.dataWidth && !isLargeMemory(info.addressWidth, info.dataWidth) && isLargeMemory(info.addressWidth, w)) {
			const ok = await dialogs.confirm({
				title: 'Create a large memory?',
				message: (
					<>
						Increasing the data width to <strong>{w} bits</strong> allocates {capacity(info.addressWidth, w)}, which may
						slow down the browser or exceed storage limits.
					</>
				),
				confirmLabel: 'Increase size',
			})
			if (!ok) return
		}
		await memoryApi.setDataWidth(w)
	}

	return (
		<>
			<section className="prop-group">
				<h3>Memory</h3>
				<div className="prop-row">
					<span className="prop-label">Name</span>
					<div className="prop-control">
						<input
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
					<span className="prop-label">Address width</span>
					<div className="prop-control">
						{editable ? (
							<WidthSelect label="Address width" value={info.addressWidth} widths={ADDRESS_WIDTHS} onChange={(w) => void changeAddressWidth(w)} />
						) : (
							<span className="prop-static">{info.addressWidth} bits</span>
						)}
					</div>
				</div>
				<div className="prop-row">
					<span className="prop-label">Data width</span>
					<div className="prop-control">
						{editable ? (
							<WidthSelect label="Data width" value={info.dataWidth} widths={DATA_WIDTHS} onChange={(w) => void changeDataWidth(w)} />
						) : (
							<span className="prop-static">{info.dataWidth} bits</span>
						)}
					</div>
				</div>
				<div className="prop-row">
					<span className="prop-label">Size</span>
					<span className="prop-static">{capacity(info.addressWidth, info.dataWidth)}</span>
				</div>
			</section>
			<section className="prop-group">
				<div className="hint subtle">
					To use this memory in a circuit, select a ROM and choose it as <em>Referenced memory contents</em>. The ROM loads
					these contents whenever the simulation starts.
				</div>
			</section>
		</>
	)
}

const typeLabels: Record<MemoryInfo['type'], string> = { memory: 'Memory', rom: 'ROM', ram: 'RAM', lookupTable: 'Lookup table' }

/** Notes about where the contents come from, shown above the cells. */
function contentsNotice(info: MemoryInfo, onClose: () => void) {
	if (info.type === 'ram' && !info.simulating) {
		return <div className="mem-notice">RAM contents exist only while simulating. Start the simulation to view and edit them.</div>
	}
	if (info.linkedMemory) {
		const linked = info.linkedMemory
		return (
			<div className="mem-notice">
				<span>
					Loaded from memory <strong>{linked.name}</strong> whenever the simulation starts.
				</span>
				{!info.simulating && (
					<button
						type="button"
						className="btn btn-sm btn-ghost"
						onClick={() => {
							onClose()
							engine.openItem(linked.uuid)
						}}
					>
						<ExternalLink size={14} /> Open memory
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
	return open ? <MemoryContentsDock /> : null
}

function MemoryContentsDock() {
	const info = useMemoryInfo('dialog')
	const close = () => engine.closeDialog()
	const [height, setHeight] = useStoredState('antares.memory.dockHeight', 320)
	const ref = useRef<HTMLElement>(null)
	// Lifts the canvas controls at the bottom (e.g. zoom) above the panel
	useLayoutEffect(() => {
		const area = ref.current?.parentElement
		area?.style.setProperty('--memory-dock-height', `${height}px`)
		return () => {
			area?.style.removeProperty('--memory-dock-height')
		}
	}, [height, !!info])
	// Close when the component no longer exists, e.g. after deleting it or opening another circuit
	useEffect(() => {
		if (info === null) close()
	}, [info === null])
	if (!info) return null
	const kind = typeLabels[info.type]

	// Drag the top edge to resize, between a toolbar's height and most of the canvas
	const startResize = (e: React.PointerEvent<HTMLDivElement>) => {
		e.preventDefault()
		const startY = e.clientY
		const startHeight = height
		const max = (e.currentTarget.closest('main')?.clientHeight ?? 800) - 80
		const move = (m: PointerEvent) => setHeight(Math.round(Math.max(160, Math.min(max, startHeight + startY - m.clientY))))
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
			style={{ height }}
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
			<div className="memory-dock-resize" role="separator" aria-orientation="horizontal" aria-label="Resize" onPointerDown={startResize} />
			<div className="memory-dock-header">
				<h2 className="truncate">
					{!info.title.startsWith(kind) && <span className="mem-dialog-kind">{kind}</span>}
					{info.title}
				</h2>
				<button type="button" className="icon-btn small" onClick={close} aria-label="Close" title="Close (Esc)">
					<X size={15} />
				</button>
			</div>
			<MemoryView target="dialog" notice={(i) => contentsNotice(i, close)} />
		</section>
	)
}

register(newItemActions, (a) => a.label, { label: 'Memory…', icon: <MemoryStick size={15} />, run: newMemory })
documentEditors.memory = MemoryDocument
documentInspectors.memory = MemoryInspector
register(canvasOverlays, (o) => o.id, { id: 'memoryContents', component: MemoryContentsPanel })
