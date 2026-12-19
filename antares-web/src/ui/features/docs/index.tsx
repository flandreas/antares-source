// Markdown documentation of circuits: the "Docs" inspector tab of the open circuit (desktop: DocumentationPanelSwing)
// and the documentation of a sub-circuit, shown from the canvas context menu (desktop: OpenDocumentationAction).
import { useEffect, useRef, useState } from 'react'
import { BookOpen, Maximize2 } from 'lucide-react'
import { engine } from '../../../core/engine'
import { DialogFrame, dialogs } from '../../Dialogs'
import { EmptyState } from '../../EmptyState'
import type { MenuEntry } from '../../Menu'
import { useEngine, useQuery, useStoredState } from '../../hooks'
import { sessionQuery } from '../help/sessionQuery'
import { circuitPanels, dialogViews, type DialogViewProps, register } from '../registry'
import { t } from '../../../i18n/en/docs'
import './docs.css'

interface CircuitDocs {
	text: string
	editable: boolean
}

/** The documentation of the open circuit, null without circuit, undefined until loaded. */
const useCircuitDocs = () => useQuery<CircuitDocs | null>('docs.circuit')

const setCircuitText = (text: string) => void engine.api.docs.setCircuitText(text)

// Read when the canvas context menu is built, so it is watched all the time
const canShowSelected = sessionQuery<boolean>('docs.canShowSelected')

/** Typing pauses after which edits are stored as one undoable change. */
const COMMIT_DELAY = 800

/** Context menu entries for the canvas: "Show documentation" while a single sub-circuit is selected. */
export function documentationMenuEntries(): MenuEntry[] {
	if (!canShowSelected()) return []
	return [{ label: t('showDocumentation'), icon: <BookOpen size={15} />, onSelect: () => void engine.api.docs.showSelected() }]
}

/** Rendered Markdown. The Markdown renderer is loaded when first needed. */
export function MarkdownView({ text, empty }: { text: string; empty: string }) {
	const [html, setHtml] = useState('')
	useEffect(() => {
		let current = true
		void import('./markdown').then((m) => current && setHtml(m.markdownToHtml(text)))
		return () => {
			current = false
		}
	}, [text])
	if (!text.trim()) return <div className="empty-small">{empty}</div>
	return (
		<div
			className="markdown"
			onClick={(e) => {
				const target = e.target instanceof Element ? e.target : null
				const container = e.currentTarget
				if (target?.closest('button.md-blocked-image')) {
					// At once, not after loading the code: not also opening a link around the image
					e.preventDefault()
					void import('./markdown').then((m) => m.loadBlockedImage(target))
				} else if (target?.closest('a[href^="#"]')) {
					// In-page links scroll the documentation; following them would navigate the editor
					e.preventDefault()
					void import('./markdown').then((m) => m.followAnchor(m.anchorLinkAt(target)!, container))
				}
			}}
			dangerouslySetInnerHTML={{ __html: html }}
		/>
	)
}

/** The documentation of a sub-circuit (desktop: DocumentationDesktopViewItemSwing). */
function DocumentationDialog(_: DialogViewProps) {
	const doc = useQuery<{ title: string; text: string } | null>('docs.dialog')
	const close = () => void engine.api.docs.closeDialog()
	if (!doc) return null
	return (
		<DialogFrame title={t('documentationOf', doc.title)} onCancel={close} wide>
			<div className="dialog-body docs-dialog-body">
				<MarkdownView text={doc.text} empty={t('noDocumentation')} />
			</div>
			<div className="dialog-actions">
				<button type="button" className="btn btn-primary" onClick={close} autoFocus>
					{t('close')}
				</button>
			</div>
		</DialogFrame>
	)
}

/**
 * Edits [text], committing changes as undoable change after a pause in typing and when leaving the field,
 * and follows external changes (e.g. undo) while not being edited.
 */
function useDocsDraft(text: string) {
	const [draft, setDraft] = useState(text)
	const editing = useRef(false)
	const timer = useRef<number | undefined>(undefined)
	// While a commit is pending, the text counts as unsaved and is committed before the page closes (Engine.setDraft)
	const owner = useRef({}).current
	useEffect(() => {
		if (!editing.current) setDraft(text)
	}, [text])
	const commit = (value = draft) => {
		window.clearTimeout(timer.current)
		timer.current = undefined
		engine.setDraft(owner, null)
		if (value !== text) setCircuitText(value)
	}
	useEffect(
		() => () => {
			window.clearTimeout(timer.current)
			engine.setDraft(owner, null)
		},
		[owner],
	)
	return {
		draft,
		change(value: string) {
			editing.current = true
			setDraft(value)
			window.clearTimeout(timer.current)
			timer.current = window.setTimeout(() => commit(value), COMMIT_DELAY)
			engine.setDraft(owner, () => commit(value))
		},
		blur() {
			editing.current = false
			commit()
		},
	}
}

type Mode = 'write' | 'preview'

/** The documentation of the open circuit, as inspector tab. */
function DocsPanel() {
	const docs = useCircuitDocs()
	const [mode, setMode] = useStoredState<Mode>('antares.docs.mode', 'preview')
	// A circuit without documentation opens in Write, ready to type (also while typing its first words), until a mode
	// is chosen; by circuit
	const circuit = useEngine(() => engine.state.circuit?.uuid) ?? ''
	const writeFirst = useRef(new Map<string, boolean>()).current
	const [, rerender] = useState(0)
	if (docs && !writeFirst.has(circuit)) writeFirst.set(circuit, !docs.text.trim())
	const { draft, change, blur } = useDocsDraft(docs?.text ?? '')
	if (docs === undefined) return <div className="docs-panel" />
	if (!docs) return <div className="inspector-empty">{t('openCircuit')}</div>
	const editable = docs.editable
	const shown: Mode = !editable ? 'preview' : writeFirst.get(circuit) ? 'write' : mode
	return (
		<div className="docs-panel">
			<div className="docs-toolbar">
				{editable ? (
					<div className="segmented small" role="tablist" aria-label={t('mode')}>
						{(['write', 'preview'] as const).map((m) => (
							<button key={m} type="button" role="tab" aria-selected={shown === m} className={shown === m ? 'selected' : ''} onClick={() => {
									writeFirst.set(circuit, false)
									setMode(m)
									rerender((n) => n + 1)
								}}>
								{m === 'write' ? t('write') : t('preview')}
							</button>
						))}
					</div>
				) : (
					<span className="docs-readonly">{t('readOnly')}</span>
				)}
				<span className="docs-spacer" />
				<button type="button" className="icon-btn small" title={t('openLarger')} onClick={() => void openLargeEditor()}>
					<Maximize2 size={14} />
				</button>
			</div>
			{shown === 'write' ? (
				<textarea
					className="docs-textarea"
					value={draft}
					spellCheck
					placeholder={t('placeholder')}
					onChange={(e) => change(e.target.value)}
					onBlur={blur}
					aria-label={t('markdownLabel')}
				/>
			) : (
				<div className="docs-preview">
					{draft.trim() ? (
						<MarkdownView text={draft} empty="" />
					) : (
						<EmptyState icon={<BookOpen size={18} />} title={t('noDocumentationYet')}>
							{editable ? t('switchToWrite') : t('noDocumentation')}
						</EmptyState>
					)}
				</div>
			)}
		</div>
	)
}

/** Edits the documentation of the open circuit side by side with its preview (desktop: "Edit & Preview"). */
function openLargeEditor() {
	return dialogs.custom<void>((done) => <LargeEditor onClose={() => done(null)} />)
}

function LargeEditor({ onClose }: { onClose: () => void }) {
	const docs = useCircuitDocs()
	const { draft, change, blur } = useDocsDraft(docs?.text ?? '')
	const close = () => {
		blur()
		onClose()
	}
	return (
		<DialogFrame title={t('documentationOf', engine.state.circuit?.name ?? '')} onCancel={close} wide>
			<div className={`docs-large${docs?.editable ? '' : ' readonly'}`}>
				{docs?.editable && (
					<textarea
						className="docs-textarea"
						value={draft}
						autoFocus
						spellCheck
						onChange={(e) => change(e.target.value)}
						onBlur={blur}
						aria-label={t('markdownLabel')}
					/>
				)}
				<div className="docs-preview">
					<MarkdownView text={draft} empty={t('nothingToPreview')} />
				</div>
			</div>
			<div className="dialog-actions">
				<span className="hint subtle docs-hint">{t('savedHint')}</span>
				<button type="button" className="btn btn-primary" onClick={close}>
					{t('done')}
				</button>
			</div>
		</DialogFrame>
	)
}

dialogViews.documentation = DocumentationDialog
register(circuitPanels, (p) => p.id, {
	id: 'docs',
	get label() {
		return t('tab')
	},
	component: DocsPanel,
})
