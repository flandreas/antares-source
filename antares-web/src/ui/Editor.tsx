// The editor shown once a project or library is open. It is loaded after the projects screen showed, or right away
// when the last place is reopened (see App.tsx), with all features (which register themselves) and its styles.
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { AlertTriangle, BookOpen, Bug, ExternalLink, PanelLeft, PanelRight, Plus } from 'lucide-react'
import { engine } from '../core/engine'
import type { EditorState } from '../core/types'
import { CanvasArea } from './CanvasArea'
import { command, commands, matches } from './commands'
import { DialogFrame, dialogs, isModalOpen } from './Dialogs'
import { ErrorBoundary } from './ErrorBoundary'
import { DragPreview } from './dragPreview'
import { Inspector } from './Inspector'
import { wiringHints } from './wiring'
import { useConnectMethod, type ThemePreference } from './preferenceStore'
import { Sidebar, type SidebarTab } from './Sidebar'
import { dialogViews, lazyComponent } from './features/registry'
import { AiChatPanel, useAiOpen } from './features/ai'
import { showIssues } from './features/analysis'
import { manualUrl, openManual, reportIssueUrl } from './features/help'
import { TopBar } from './TopBar'
import { AntaresMark } from './AntaresMark'
import { formatShortcut, isMac, isTypingTarget, useEditorState, useEngine, useMediaQuery, useStoredState } from './hooks'
import { itemNames, kindLabel } from './projectActions'
import { exportOpen, PROJECTS_SHORTCUT } from './projectMenu'
import { currentPlace, goTo, lastPlace, placeFromUrl, showPlace, type GoToResult, type Place } from './places'
import { libraryApi } from './features/library/api'
import { editorMounted, whenIdle } from './editorLoader'
import { installTabListKeyboard } from './a11y'
import { t } from '../i18n/en/app'
import { t as common } from '../i18n/en/common'
import './features'
import '../styles/editor.css'

installTabListKeyboard()

// Dialogs that are rarely opened, loaded when needed
const PreferencesDialog = lazyComponent(() => import('./Preferences').then((m) => m.PreferencesDialog))
const ShortcutsDialog = lazyComponent(() => import('./Shortcuts').then((m) => m.ShortcutsDialog))

/** What the editor shares with the shell around it (see App.tsx), which shows the projects screen. */
export interface EditorProps {
	dark: boolean
	theme: ThemePreference
	systemDark: boolean
	onThemeChange: (theme: ThemePreference) => void
	onToggleTheme: () => void
	/** Whether the projects screen covers the editor */
	projectsVisible: boolean
	setShowProjects: (show: boolean) => void
	/** While the last place is being reopened, the project picker must not flash up */
	restoring: boolean
	setRestoring: (restoring: boolean) => void
	/** Receives the classes of the shell's `.app` element, which lay out the panels */
	onLayout: (className: string) => void
}

/** The editor: top bar, panels, canvas and the features' views. Loaded after the projects screen showed. */
export function Editor({
	dark,
	theme,
	systemDark,
	onThemeChange,
	onToggleTheme,
	projectsVisible,
	setShowProjects,
	restoring,
	setRestoring,
	onLayout,
}: EditorProps) {
	const state = useEditorState()
	const [showShortcuts, setShowShortcuts] = useState(false)
	const [showPreferences, setShowPreferences] = useState(false)
	// Set while opening a place from the URL or the history, which must not add history entries itself
	const navigating = useRef(false)
	const [sidebarDocked, setSidebarDocked] = useStoredState('antares.showSidebar', true)
	const [inspectorDocked, setInspectorDocked] = useStoredState('antares.showInspector', true)
	const [sidebarTab, setSidebarTab] = useStoredState<SidebarTab>('antares.sidebarTab', 'components')
	const inlineCreatingRef = useRef(false)
	const lastSwitchedEmptyRef = useRef<string | null>(null)
	// On narrow screens the panels float over the canvas (see app.css): they start closed and open one at a time
	const sidebarFloats = useMediaQuery('(max-width: 560px)')
	const inspectorFloats = useMediaQuery('(max-width: 860px)')
	const aiOpen = useAiOpen() && !!state.circuit && !state.document
	const [drawer, setDrawer] = useState<'sidebar' | 'inspector' | null>(null)
	const sidebar = sidebarFloats ? drawer === 'sidebar' : sidebarDocked
	const inspector = inspectorFloats ? drawer === 'inspector' : inspectorDocked
	const floatingDrawer = (sidebarFloats && drawer === 'sidebar') || (inspectorFloats && drawer === 'inspector')
	const closeDrawer = () => {
		;(document.activeElement as HTMLElement | null)?.blur()
		setDrawer(null)
	}
	const toggleDrawer = (panel: 'sidebar' | 'inspector') => setDrawer((d) => (d === panel ? null : panel))
	const toggleSidebar = () => (sidebarFloats ? toggleDrawer('sidebar') : setSidebarDocked(!sidebarDocked))
	const toggleInspector = () => (inspectorFloats ? toggleDrawer('inspector') : setInspectorDocked(!inspectorDocked))

	// Clear floating drawer state when resizing back to desktop widths
	useEffect(() => {
		if (!floatingDrawer && drawer) setDrawer(null)
	}, [floatingDrawer, drawer])

	// A floating panel closes when the backdrop/canvas is touched or with Escape
	useEffect(() => {
		if (!floatingDrawer) return
		const onPointer = (e: PointerEvent) => {
			if ((e.target as Element | null)?.closest('.canvas-area')) closeDrawer()
		}
		const onKey = (e: KeyboardEvent) => {
			if (e.key !== 'Escape' || isModalOpen() || isTypingTarget(e.target)) return
			// Only closes the panel, without also leaving a sub-circuit (see the keyboard handler below)
			e.stopPropagation()
			closeDrawer()
		}
		document.addEventListener('pointerdown', onPointer, true)
		document.addEventListener('keydown', onKey)
		return () => {
			document.removeEventListener('pointerdown', onPointer, true)
			document.removeEventListener('keydown', onKey)
		}
	}, [floatingDrawer])

	// Switch the sidebar to Components when an empty circuit opens (after any inline naming finishes), but not while
	// returning to the last place
	useEffect(() => {
		const uuid = state.circuit?.uuid ?? null
		if (!uuid || uuid === lastSwitchedEmptyRef.current || restoring || navigating.current) return
		if (state.componentCount === 0 && state.mode === 'edit' && !state.document && state.view === 'circuit') {
			if (!inlineCreatingRef.current) {
				lastSwitchedEmptyRef.current = uuid
				setSidebarTab('components')
			}
		}
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [state.circuit?.uuid, state.componentCount, state.mode, state.document, state.view, restoring])

	const handleInlineCreateState = (phase: 'start' | 'done') => {
		if (phase === 'start') {
			inlineCreatingRef.current = true
		} else {
			inlineCreatingRef.current = false
			const s = engine.state
			if (s.circuit && s.componentCount === 0 && s.mode === 'edit' && !s.document && s.view === 'circuit') {
				lastSwitchedEmptyRef.current = s.circuit.uuid
				setSidebarTab('components')
			}
		}
	}

	const createQuickCircuit = () => {
		const existing = itemNames('circuit')
		let i = 1
		while (existing.includes(common('circuitName', i))) i++
		engine.createCircuit(common('circuitName', i), 'digital')
	}

	// Reopens the project and item of the URL or of the last visit, and follows Back/Forward. Runs after CanvasArea
	// has bound the canvases (child effects run first). [source]: where the place comes from; the user expects to get
	// to places of links and of the history, so missing ones are reported.
	const navigate = async (place: Place | null, source: 'link' | 'history' | 'lastVisit') => {
		// Text typed into a field belongs to the place being left
		engine.commitDrafts()
		navigating.current = true
		try {
			if (!place) {
				// Back to the projects screen: the project is closed, which also frees its memory
				if (engine.state.project) await libraryApi.close()
				return
			}
			const result = await goTo(place).catch((): GoToResult => 'missing')
			if (result !== 'missing') setShowProjects(false)
			if (result === 'noItem' && source !== 'lastVisit') engine.message('info', '', t('itemNotFound'))
			// Projects are stored per browser: a link from elsewhere may point to one that isn't here
			if (result === 'missing' && source === 'link') engine.message('info', '', t(place.kind === 'project' ? 'projectNotFound' : 'libraryNotFound'))
			if (result === 'missing' && source === 'history') engine.message('info', '', t(place.kind === 'project' ? 'projectGone' : 'libraryGone'))
			showPlace(currentPlace(), true)
		} finally {
			navigating.current = false
		}
	}
	useEffect(() => {
		const linked = placeFromUrl()
		void navigate(linked ?? lastPlace(), linked ? 'link' : 'lastVisit').then(() => setRestoring(false))
		const onPopState = () => void navigate(placeFromUrl(), 'history')
		window.addEventListener('popstate', onPopState)
		return () => window.removeEventListener('popstate', onPopState)
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [])

	// Keeps the URL on the open project and item
	const openItem = state.document?.uuid ?? state.circuit?.uuid ?? null
	useEffect(() => {
		if (!restoring && !navigating.current) showPlace(currentPlace())
	}, [restoring, state.project?.uuid, state.project?.kind, openItem])

	useEffect(() => {
		const onKey = (e: KeyboardEvent) => {
			if (isTypingTarget(e.target) || isModalOpen()) return
			// While simulating, characters typed on the canvas go to the circuit (e.g. a keyboard component)
			const plainChar = e.key.length === 1 && !e.metaKey && !e.ctrlKey && !e.altKey
			if (plainChar && engine.state.mode === 'simulate' && e.target instanceof HTMLCanvasElement) return
			if (e.key === '?' && !e.metaKey && !e.ctrlKey) {
				e.preventDefault()
				setShowShortcuts(true)
				return
			}
			if (e.key === 'Escape' && engine.state.breadcrumbs.length > 1) {
				e.preventDefault()
				engine.navigateTo(engine.state.breadcrumbs.length - 2)
				return
			}
			if (matches(e, 'Mod+\\')) {
				e.preventDefault()
				toggleSidebar()
				return
			}
			if (matches(e, PROJECTS_SHORTCUT)) {
				e.preventDefault()
				setShowProjects(true)
				return
			}
			// Clipboard shortcuts are handled by the copy/cut/paste events below
			if (matches(e, 'Mod+C') || matches(e, 'Mod+X') || matches(e, 'Mod+V')) return
			for (const c of commands) {
				const shortcuts = [c.shortcut, ...(c.altShortcuts ?? [])].filter(Boolean) as string[]
				if (shortcuts.some((s) => matches(e, s))) {
					e.preventDefault()
					const s = engine.state
					if (c.checkedByEngine ? s.mode === 'edit' && !!s.circuit && !s.document : c.enabled(s)) void c.run()
					return
				}
			}
		}
		const onCopy = (e: ClipboardEvent) => {
			if (isTypingTarget(e.target) || isModalOpen() || window.getSelection()?.toString()) return
			const action = e.type === 'cut' ? 'cut' : 'copy'
			// The engine decides whether there is something to copy: the page's state may not know the selection yet
			const s = engine.state
			if (s.mode === 'edit' && s.circuit && !s.document) {
				e.preventDefault()
				void engine.perform(action)
			}
		}
		const onPaste = (e: ClipboardEvent) => {
			if (isTypingTarget(e.target) || isModalOpen() || engine.state.mode !== 'edit') return
			const text = e.clipboardData?.getData('text/plain') ?? ''
			e.preventDefault()
			// Content copied in another tab or the desktop app arrives as XML through the system clipboard
			if (text.trimStart().startsWith('<')) void engine.pasteText(text)
			else void engine.perform('paste')
		}
		window.addEventListener('keydown', onKey)
		document.addEventListener('copy', onCopy)
		document.addEventListener('cut', onCopy)
		document.addEventListener('paste', onPaste)
		return () => {
			window.removeEventListener('keydown', onKey)
			document.removeEventListener('copy', onCopy)
			document.removeEventListener('cut', onCopy)
			document.removeEventListener('paste', onPaste)
		}
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [sidebar, sidebarFloats, sidebarDocked])

	const workspaceRef = useRef<HTMLDivElement>(null)

	useLayoutEffect(() => {
		if (workspaceRef.current) workspaceRef.current.inert = projectsVisible
	}, [projectsVisible])

	const layout = `${sidebar ? '' : ' no-sidebar'}${inspector ? '' : ' no-inspector'}${aiOpen ? ' has-ai' : ''}`
	useLayoutEffect(() => onLayout(layout), [layout, onLayout])

	// Last: the projects screen opens projects only once the editor is there (canvases bound, last place restored)
	useEffect(() => {
		editorMounted()
		// The command search is opened with a shortcut and should come up at once
		return whenIdle(() => void import('./features/find/CommandPalette'))
	}, [])

	return (
		<>
			<div ref={workspaceRef} className="app-workspace" aria-hidden={projectsVisible || undefined}>
				{/* Past the top bar and the sidebar in one step (hidden until focused) */}
				<a className="skip-link" href="#editor" onClick={skipToEditor}>
					{t('skipToEditor')}
				</a>
				<TopBar
					state={state}
					dark={dark}
					onToggleTheme={onToggleTheme}
					onShowShortcuts={() => setShowShortcuts(true)}
					onShowProjects={() => setShowProjects(true)}
					onShowPreferences={() => setShowPreferences(true)}
					menuActions={{
						showProjects: () => setShowProjects(true),
						toggleSidebar,
						toggleInspector,
						toggleTheme: onToggleTheme,
						showShortcuts: () => setShowShortcuts(true),
						showPreferences: () => setShowPreferences(true),
						showAbout: () => void showAbout(),
					}}
				/>
				{sidebar && (
					<Sidebar
						state={state}
						tab={sidebarTab}
						onTabChange={setSidebarTab}
						onClose={sidebarFloats ? () => setDrawer(null) : undefined}
						onItemOpen={sidebarFloats ? () => setDrawer(null) : undefined}
						onInlineCreateState={handleInlineCreateState}
					/>
				)}
				<CanvasArea state={state} />
				{state.project && !state.circuit && !state.document && !restoring && (
					<div className="canvas-empty no-circuit-overlay">
						<div className="canvas-empty-card no-circuit-card">
							<strong>{t('noCircuitOpen')}</strong>
							<span>{t('noCircuitHint')}</span>
							{state.mode === 'edit' && (
								<button type="button" className="btn btn-primary btn-sm" onClick={createQuickCircuit}>
									<Plus size={14} /> {t('newCircuit')}
								</button>
							)}
						</div>
					</div>
				)}
				{aiOpen && <AiChatPanel />}
				{floatingDrawer && (
					<div
						className="drawer-backdrop"
						aria-hidden="true"
						onPointerDown={(e) => {
							e.preventDefault()
							closeDrawer()
						}}
					/>
				)}
				{inspector && <Inspector state={state} onClose={inspectorFloats ? closeDrawer : undefined} />}
				<StatusBar
					sidebar={sidebar}
					inspector={inspector}
					onToggleSidebar={toggleSidebar}
					onToggleInspector={toggleInspector}
				/>
			</div>
			{showShortcuts && <ShortcutsDialog onClose={() => setShowShortcuts(false)} />}
			{showPreferences && (
				<PreferencesDialog
					theme={theme}
					systemDark={systemDark}
					onThemeChange={onThemeChange}
					onClose={() => setShowPreferences(false)}
				/>
			)}
			{state.dialog && <FeatureDialog state={state} />}
			<DragPreview />
		</>
	)
}

/** Focuses the open document's main content or first control, or the visible circuit or symbol canvas. */
function skipToEditor(e: React.MouseEvent) {
	e.preventDefault()
	const main = document.querySelector<HTMLElement>('main.canvas-area')
	const visible = (el: HTMLElement) => el.offsetParent !== null
	const host = main?.querySelector<HTMLElement>('.document-host')
	// A document's main content (e.g. a truth table's grid) rather than its first control (a view tab)
	const content = host?.querySelector<HTMLElement>('[data-skip-target]')
	if (content && visible(content)) return content.focus()
	const candidates = host
		? host.querySelectorAll<HTMLElement>('input, textarea, select, button, [tabindex="0"], [contenteditable="true"]')
		: main?.querySelectorAll<HTMLElement>('canvas.editor-canvas:not(.hidden)')
	const target = [...(candidates ?? [])].find((el) => visible(el) && !el.matches(':disabled')) ?? main
	target?.focus()
}

/** Shows the document that the editor opened in a dialog, e.g. memory contents. */
function FeatureDialog({ state }: { state: EditorState }) {
	const View = state.dialog ? dialogViews[state.dialog.kind] : undefined
	if (!View) return null
	const close = () => engine.closeDialog()
	return (
		<ErrorBoundary
			key={state.dialog?.kind}
			fallback={() => (
				<DialogFrame title={t('somethingWentWrong')} onCancel={close}>
					<div className="dialog-body">
						<p className="field-error">{t('dialogNotShown')}</p>
					</div>
					<div className="dialog-actions">
						<button type="button" className="btn btn-primary" onClick={close}>
							{common('close')}
						</button>
					</div>
				</DialogFrame>
			)}
		>
			<View state={state} onClose={close} />
		</ErrorBoundary>
	)
}

/** Shows version and background information. */
function showAbout() {
	const docsUrl = manualUrl()
	return dialogs.custom<null>(
		(done) => (
			<DialogFrame title={t('aboutTitle')} onCancel={() => done(null)}>
				<div className="dialog-body about">
					<AntaresMark size={36} />
					<p>
						<strong>Antares</strong> {__APP_VERSION__}
						<br />
						{t('aboutSummary')}
					</p>
					<p className="subtle">{t('aboutWeb')}</p>
					<div className="about-links">
						<a
							href={docsUrl}
							target="_blank"
							rel="noopener noreferrer"
							className="btn btn-sm"
							onClick={(e) => {
								e.preventDefault()
								openManual()
							}}
						>
							<BookOpen size={14} /> {t('documentation')}
						</a>
						<a
							href="https://www.antarescircuit.io"
							target="_blank"
							rel="noopener noreferrer"
							className="btn btn-sm"
						>
							<ExternalLink size={14} /> {t('website')}
						</a>
						<a
							href={reportIssueUrl()}
							target="_blank"
							rel="noopener noreferrer"
							className="btn btn-sm"
						>
							<Bug size={14} /> {t('reportIssue')}
						</a>
					</div>
				</div>
				<div className="dialog-actions">
					{/* Information only: a neutral Close (settings dialogs end with Done) */}
					<button type="button" className="btn" onClick={() => done(null)}>
						{common('close')}
					</button>
				</div>
			</DialogFrame>
		),
		'about',
	)
}

function StatusBar({
	sidebar,
	inspector,
	onToggleSidebar,
	onToggleInspector,
}: {
	sidebar: boolean
	inspector: boolean
	onToggleSidebar: () => void
	onToggleInspector: () => void
}) {
	const state = useEditorState()
	const properties = useEngine(() => engine.properties)
	const sheet = state.circuit ? properties : null
	const isWire =
		state.selectionCount === 1 &&
		!!sheet &&
		!sheet.isCircuit &&
		sheet.properties.some((p) => p.key === 'layout.type' || p.key === 'netView.style')
	const wiring = wiringHints(useConnectMethod())
	// Touch screens get no key hints
	const touch = useMediaQuery('(pointer: coarse)')
	const hint = (() => {
		if (state.document) return t('editingDocument', kindLabel(state.document.kind), state.document.name)
		if (!state.circuit) return t('noCircuitOpen')
		if (state.mode === 'simulate')
			return state.paused ? t('simulationPaused') : t(touch ? 'simulatingTouch' : 'simulating')
		if (state.breadcrumbs.length > 1) return t(touch ? 'viewingSubCircuitTouch' : 'viewingSubCircuit')
		if (state.view === 'symbol') return t('editingSymbol')
		// The engine's tool hints name the Alt key like the desktop; Macs call it ⌥
		if (state.toolStatus) return isMac ? state.toolStatus.replace(/\bAlt\b/g, '⌥') : state.toolStatus
		if (state.selectionCount > 1) return t('itemsSelected', state.selectionCount)
		if (state.selectionCount === 1) {
			// The key the Edit menu shows for Delete (⌫ on a Mac, Entf on a German keyboard)
			const deleteKey = formatShortcut(command('delete').shortcut ?? 'Delete')
			if (isWire) return touch ? t('wireSelectedTouch') : t('wireSelected', deleteKey)
			if (touch) return t('componentSelectedTouch')
			if (state.actions.rotateRight) return t('rotatableSelected', deleteKey)
			return t('componentSelected', deleteKey)
		}
		return t('idle', wiring.status)
	})()
	const library = state.project?.kind === 'library'
	return (
		<footer className="statusbar">
			<button type="button" className="status-toggle" aria-pressed={sidebar} onClick={onToggleSidebar} title={t('toggleSidebar')}>
				<PanelLeft size={13} aria-hidden="true" />
				{t('sidebar')}
			</button>
			{state.project && (state.saveStatus === 'failed' || state.saveStatus === 'unavailable') ? (
				<span className="status-save-failed" title={engine.saveErrorMessage ?? undefined}>
					<AlertTriangle size={12} />
					<span className="truncate">{t(state.saveStatus === 'unavailable' ? 'cantStore' : 'cantSave')}</span>
					<button type="button" className="status-action" onClick={exportOpen}>
						{library ? t('exportLibrary') : t('exportProject')}
					</button>
				</span>
			) : (
				<span className="status-text status-hint truncate">{hint}</span>
			)}
			<span className="status-spacer" />
			{state.issues > 0 && (
				<button type="button" className="status-issues" title={t('showIssues')} onClick={showIssues}>
					<AlertTriangle size={12} /> {t('issues', state.issues)}
				</button>
			)}
			<button
				type="button"
				className="status-toggle"
				aria-pressed={inspector}
				onClick={onToggleInspector}
				title={t('toggleInspector')}
			>
				{t('inspector')}
				<PanelRight size={13} aria-hidden="true" />
			</button>
		</footer>
	)
}
