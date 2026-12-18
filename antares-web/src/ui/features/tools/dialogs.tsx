// Dialogs of the editing tools: a sub-circuit's symbol (desktop: EditSubGraphVerticeViewPanel), port renaming
// (GraphPortRenamingPanelSwing) and embedding a circuit in a web page (MetaGraphEmbedPanel).
import { useEffect, useRef, useState } from 'react'
import { Copy, Redo2, Undo2 } from 'lucide-react'
import { engine } from '../../../core/engine'
import { matches } from '../../commands'
import { DialogFrame, dialogs } from '../../Dialogs'
import { formatShortcut, isTypingTarget, useStoredState } from '../../hooks'
import { useEngineCanvas } from '../../engineCanvas'
import { toolsApi, useCanEditPorts, usePorts, useSymbolHistory, useToolsState, type CircuitPort } from './api'
import { ToolStrip, useToolShortcuts } from './ToolStrip'
import { t } from '../../../i18n/en/toolDialogs'

/** ---- Symbol of a single sub-circuit */

/**
 * Edits how the selected sub-circuit looks in this circuit only. Changes inside the dialog can be undone there;
 * applying them is a single undoable change of the circuit.
 */
export async function editSubCircuitSymbol() {
	const name = await toolsApi.beginEditSymbol()
	if (!name) return
	await dialogs.custom<boolean>((done) => <SymbolDialog name={name} done={done} />)
}

function SymbolDialog({ name, done }: { name: string; done: (apply: boolean | null) => void }) {
	const canvas = useEngineCanvas('tools.bindSymbolCanvas')
	const tools = useToolsState()
	const history = useSymbolHistory()

	const close = (apply: boolean) => {
		void toolsApi.endEditSymbol(apply)
		done(apply)
	}

	useToolShortcuts(true, true)

	// The main window's shortcuts are inactive while a dialog is open; handle the ones that make sense here
	useEffect(() => {
		const onKey = (e: KeyboardEvent) => {
			if (isTypingTarget(e.target)) return
			if (matches(e, 'Mod+Z') || matches(e, 'Mod+Shift+Z') || matches(e, 'Mod+Y')) {
				e.preventDefault()
				void toolsApi.undoSymbol(!matches(e, 'Mod+Z'))
			} else if (e.key === 'Delete' || e.key === 'Backspace') {
				e.preventDefault()
				void engine.perform('delete')
			} else if (matches(e, 'Mod+A')) {
				e.preventDefault()
				void engine.perform('selectAll')
			} else if (matches(e, 'R') || matches(e, 'Shift+R')) {
				e.preventDefault()
				void engine.perform(e.shiftKey ? 'rotateLeft' : 'rotateRight')
			}
		}
		window.addEventListener('keydown', onKey)
		return () => window.removeEventListener('keydown', onKey)
	}, [])

	return (
		<DialogFrame title={t('symbolTitle', name)} onCancel={() => close(false)} wide>
			<div className="symbol-dialog-body">
				{tools && <ToolStrip tools={tools} className="in-dialog" />}
				<div className="symbol-dialog-canvas">
					<canvas ref={canvas} aria-label={t('symbolEditor')} />
				</div>
			</div>
			<div className="dialog-actions symbol-dialog-actions">
				<button
					type="button"
					className="icon-btn"
					disabled={!history?.canUndo}
					title={t('undo', formatShortcut('Mod+Z'))}
					onClick={() => void toolsApi.undoSymbol(false)}
				>
					<Undo2 size={15} />
				</button>
				<button
					type="button"
					className="icon-btn"
					disabled={!history?.canRedo}
					title={t('redo', formatShortcut('Mod+Shift+Z'))}
					onClick={() => void toolsApi.undoSymbol(true)}
				>
					<Redo2 size={15} />
				</button>
				<span className="tools-note symbol-dialog-hint">{t('symbolHint')}</span>
				<button type="button" className="btn" onClick={() => close(false)}>
					{t('cancel')}
				</button>
				<button type="button" className="btn btn-primary" onClick={() => close(true)}>
					{t('apply')}
				</button>
			</div>
		</DialogFrame>
	)
}

/** ---- Port renaming */

export async function renamePorts() {
	await dialogs.custom<void>((done) => <PortRenamingDialog done={() => done(null)} />)
}

function PortRenamingDialog({ done }: { done: () => void }) {
	const ports = usePorts()
	const editable = useCanEditPorts() ?? false
	const [zoom, setZoom] = useStoredState('antares.portRenaming.zoomToPort', true)
	const [error, setError] = useState('')
	const [selected, setSelected] = useState<number | null>(null)

	const select = (id: number) => {
		if (selected === id) return
		setSelected(id)
		void toolsApi.focusPort(id, zoom)
	}

	return (
		<DialogFrame title={t('renameTitle')} onCancel={done}>
			<div className="dialog-body port-renaming">
				<label className="port-renaming-zoom">
					<input type="checkbox" checked={zoom} onChange={(e) => setZoom(e.target.checked)} />
					{t('zoomToPort')}
				</label>
				{!ports ? (
					<div className="port-renaming-table" />
				) : ports.length === 0 ? (
					<div className="empty-small">{t('noPorts')}</div>
				) : (
					<div className="port-renaming-table" role="table">
						<div className="port-renaming-row header" role="row">
							<span role="columnheader">{t('name')}</span>
							<span role="columnheader">{t('type')}</span>
						</div>
						{ports.map((port) => (
							<PortRow
								key={port.id}
								port={port}
								editable={editable}
								selected={selected === port.id}
								onFocus={() => select(port.id)}
								onError={setError}
							/>
						))}
					</div>
				)}
				<div className={`port-renaming-error${error ? '' : ' empty'}`} role="alert">
					{error}
				</div>
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn btn-primary" onClick={done}>
					{t('close')}
				</button>
			</div>
		</DialogFrame>
	)
}

function PortRow({
	port,
	editable,
	selected,
	onFocus,
	onError,
}: {
	port: CircuitPort
	editable: boolean
	selected: boolean
	onFocus: () => void
	onError: (error: string) => void
}) {
	const [draft, setDraft] = useState(port.name)
	const editing = useRef(false)
	useEffect(() => {
		if (!editing.current) setDraft(port.name)
	}, [port.name])
	const commit = async () => {
		editing.current = false
		if (draft === port.name) return
		const error = await toolsApi.renamePort(port.id, draft)
		onError(error)
		if (error) setDraft(port.name)
	}
	return (
		<div className={`port-renaming-row${selected ? ' selected' : ''}`} role="row">
			<input
				className="input"
				value={draft}
				readOnly={!editable}
				aria-label={t('nameOf', port.name)}
				onFocus={(e) => {
					onFocus()
					e.target.select()
				}}
				onChange={(e) => {
					editing.current = true
					setDraft(e.target.value)
				}}
				onBlur={() => void commit()}
				onKeyDown={(e) => {
					if (e.key === 'Enter') {
						e.preventDefault()
						void commit()
						const inputs = [...document.querySelectorAll<HTMLInputElement>('.port-renaming-row input')]
						inputs[inputs.indexOf(e.currentTarget) + 1]?.focus()
					} else if (e.key === 'Escape' && draft !== port.name) {
						// Revert the field instead of closing the dialog
						e.preventDefault()
						e.nativeEvent.stopImmediatePropagation()
						editing.current = false
						setDraft(port.name)
					}
				}}
			/>
			<span className={`port-type ${port.input ? 'in' : 'out'}`}>{port.type}</span>
		</div>
	)
}

/** ---- Embedding */

export async function showEmbedCode() {
	const themes = await toolsApi.embedThemes()
	await dialogs.custom<void>((done) => <EmbedDialog themes={themes} done={() => done(null)} />)
}

function EmbedDialog({ themes, done }: { themes: string[]; done: () => void }) {
	const [theme, setTheme] = useStoredState('antares.embed.theme', themes[0] ?? '')
	const shownTheme = themes.includes(theme) ? theme : (themes[0] ?? '')
	const [code, setCode] = useState('')
	useEffect(() => {
		let current = true
		void toolsApi.embedCode(shownTheme).then((c) => current && setCode(c))
		return () => {
			current = false
		}
	}, [shownTheme])
	const copy = async () => {
		await navigator.clipboard.writeText(code)
		engine.message('success', '', t('copied'))
	}
	return (
		<DialogFrame title={t('embedTitle')} onCancel={done} wide>
			<div className="dialog-body embed-dialog">
				<label className="embed-theme">
					<span>{t('theme')}</span>
					<select className="input select" value={theme} onChange={(e) => setTheme(e.target.value)}>
						{themes.map((name) => (
							<option key={name} value={name}>
								{name}
							</option>
						))}
					</select>
				</label>
				<textarea className="input embed-code" readOnly value={code} rows={8} spellCheck={false} onFocus={(e) => e.target.select()} />
				<p className="tools-note">{t('embedNote')}</p>
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn" disabled={!code} onClick={copy}>
					<Copy size={14} /> {t('copy')}
				</button>
				<button type="button" className="btn btn-primary" onClick={done}>
					{t('close')}
				</button>
			</div>
		</DialogFrame>
	)
}
