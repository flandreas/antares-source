import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { AlertTriangle, BookOpen, Bug, ExternalLink, PanelLeft, PanelRight, Plus } from 'lucide-react'
import { engine } from '../core/engine'
import { updates } from '../core/updates'
import type { EditorState } from '../core/types'
import { CanvasArea } from './CanvasArea'
import { commands, matches } from './commands'
import { DialogFrame, DialogHost, dialogs, isModalOpen } from './Dialogs'
import { ErrorBoundary } from './ErrorBoundary'
import { DragPreview } from './dragPreview'
import { Inspector } from './Inspector'
import {
	PreferencesDialog,
	readThemePreference,
	storedConnectMethod,
	storeThemePreference,
	useConnectMethod,
	wiringHints,
	type ThemePreference,
} from './Preferences'
import { ProjectsScreen } from './Projects'
import { ShortcutsDialog } from './Shortcuts'
import { Sidebar, type SidebarTab } from './Sidebar'
import { Toasts } from './Toasts'
import { dialogViews } from './features/registry'
import { AiChatPanel, useAiOpen } from './features/ai'
import { showIssues } from './features/analysis'
import { manualUrl, openManual, reportIssueUrl } from './features/help'
import { applyReducedMotion } from './features/simulation/api'
import { AntaresMark, TopBar } from './TopBar'
import { isMac, isTypingTarget, useEditorState, useEngine, useMediaQuery, useStoredState } from './hooks'
import { itemNames, kindLabel } from './projectActions'
import { exportOpen, PROJECTS_SHORTCUT } from './projectMenu'
import { currentPlace, goTo, lastPlace, placeFromUrl, showPlace, type GoToResult, type Place } from './places'
import { libraryApi } from './features/library/api'
import { t } from '../i18n/en/app'
import { t as common } from '../i18n/en/common'

engine.confirmHandler = (question) =>
	dialogs.confirm({ title: 'Antares', message: question, confirmLabel: common('yes'), cancelLabel: common('no') })

let booting: Promise<boolean> | null = null

/**
 * Takes the tab lock and starts the engine if this tab may edit; resolves whether it may. Called before React renders
 * for the first time (see main.tsx), so that the engine downloads in parallel with the page.
 */
export function boot(): Promise<boolean> {
	// Not while switching to a new version, which reloads the page
	return (booting ??= updates.settled.then(() => engine.tabLock.tryAcquire()).then((acquired) => {
		if (acquired) {
			const theme = readThemePreference()
			const dark = theme === 'dark' || (theme === 'system' && window.matchMedia('(prefers-color-scheme: dark)').matches)
			// Failures are shown once the App handles the same promise
			engine.start(dark).catch(() => {})
		}
		return acquired
	}))
}

export function App() {
	const [themePref, setThemePref] = useState<ThemePreference>(readThemePreference)
	const systemDark = useMediaQuery('(prefers-color-scheme: dark)')
	const dark = themePref === 'system' ? systemDark : themePref === 'dark'
	// 'busy': another tab edits the projects, 'moved': another tab took over from this one
	const [status, setStatus] = useState<'loading' | 'ready' | 'failed' | 'busy' | 'moved'>('loading')
	const [error, setError] = useState('')
	const darkRef = useRef(dark)
	darkRef.current = dark

	useEffect(() => {
		// Switch the canvas theme first when running, so thumbnails re-render in the new theme
		if (engine.started) engine.setDark(dark)
		document.documentElement.dataset.theme = dark ? 'dark' : 'light'
	}, [dark])

	const changeTheme = (next: ThemePreference) => {
		storeThemePreference(next)
		setThemePref(next)
	}

	const start = () =>
		engine.start(darkRef.current).then(
			() => {
				// Another tab took over while starting: this tab already shows that
				if (!engine.tabLock.held) return
				engine.setConnectMethod(storedConnectMethod())
				engine.setDark(darkRef.current)
				void applyReducedMotion()
				engine.onFatal((message) => {
					setError(message)
					setStatus('failed')
				})
				setStatus('ready')
			},
			(e: unknown) => {
				if (!engine.tabLock.held) return
				console.error(e)
				setError(e instanceof Error ? e.message : String(e))
				setStatus('failed')
			},
		)

	useEffect(() => {
		engine.tabLock.onLost = () => setStatus('moved')
		void boot().then((acquired) => (acquired ? start() : setStatus('busy')))
		// Theme changes after start are applied through the dark effect
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [])

	// Continues in this tab once the other one is closed. Only a visible tab waits, so that reloading the other tab
	// doesn't hand the projects to a tab in the background.
	const waiting = status === 'busy' || status === 'moved'
	const wait = useRef<AbortController | null>(null)
	const stopWaiting = () => {
		wait.current?.abort()
		wait.current = null
	}
	useEffect(() => {
		if (!waiting) return
		const update = () => {
			if (document.visibilityState === 'visible' && !wait.current) {
				const controller = new AbortController()
				wait.current = controller
				void engine.tabLock.acquireWhenFree(controller.signal).then((acquired) => {
					if (acquired) continueHere(status === 'moved')
					// The editing tab only reloaded and took the lock back: wait for it again
					else if (wait.current === controller) {
						wait.current = null
						update()
					}
				})
			} else if (document.visibilityState === 'hidden') {
				stopWaiting()
			}
		}
		update()
		document.addEventListener('visibilitychange', update)
		return () => {
			document.removeEventListener('visibilitychange', update)
			stopWaiting()
		}
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [waiting])

	// This tab's copy of the projects is outdated once another tab edited them, so it loads them again
	const continueHere = (wasStarted: boolean) => {
		if (wasStarted) location.reload()
		else {
			setStatus('loading')
			void start()
		}
	}

	const takeOver = async () => {
		const wasStarted = status === 'moved'
		stopWaiting()
		setStatus('loading')
		await engine.tabLock.takeOver()
		continueHere(wasStarted)
	}

	if (status === 'loading') return <Splash />
	if (status === 'busy' || status === 'moved') return <OtherTab moved={status === 'moved'} onUseHere={() => void takeOver()} />
	if (status === 'failed') return <Failure message={error} started={engine.started} />
	return (
		<Editor
			dark={dark}
			theme={themePref}
			systemDark={systemDark}
			onThemeChange={changeTheme}
			onToggleTheme={() => changeTheme(dark ? 'light' : 'dark')}
		/>
	)
}

function Splash() {
	return (
		<div className="splash">
			<AntaresMark size={40} />
			<div className="splash-title">Antares</div>
			<div className="splash-bar">
				<span />
			</div>
		</div>
	)
}

/** Shown while another tab edits the projects stored in this browser. */
function OtherTab({ moved, onUseHere }: { moved: boolean; onUseHere: () => void }) {
	return (
		<div className="splash">
			<AntaresMark size={40} />
			<div className="splash-title">{moved ? t('openedElsewhere') : t('openElsewhere')}</div>
			<p className="subtle">{t('oneTabOnly')}</p>
			<button type="button" className="btn btn-primary" onClick={onUseHere}>
				{t('useHere')}
			</button>
		</div>
	)
}

function Failure({ message, started }: { message: string; started: boolean }) {
	return (
		<div className="splash">
			<AlertTriangle size={32} color="var(--danger)" />
			<div className="splash-title">{started ? t('editorStopped') : t('editorCouldNotStart')}</div>
			<p className="subtle">{message}</p>
			<button type="button" className="btn" onClick={() => location.reload()}>
				{t('reload')}
			</button>
		</div>
	)
}

function Editor({
	dark,
	theme,
	systemDark,
	onThemeChange,
	onToggleTheme,
}: {
	dark: boolean
	theme: ThemePreference
	systemDark: boolean
	onThemeChange: (theme: ThemePreference) => void
	onToggleTheme: () => void
}) {
	const state = useEditorState()
	const [showProjects, setShowProjects] = useState(false)
	const [showShortcuts, setShowShortcuts] = useState(false)
	const [showPreferences, setShowPreferences] = useState(false)
	// While the last place is being reopened, the project picker must not flash up
	const [restoring, setRestoring] = useState(() => (placeFromUrl() ?? lastPlace()) !== null)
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
					if (c.enabled(engine.state)) void c.run()
					return
				}
			}
		}
		const onCopy = (e: ClipboardEvent) => {
			if (isTypingTarget(e.target) || isModalOpen() || window.getSelection()?.toString()) return
			const action = e.type === 'cut' ? 'cut' : 'copy'
			if (engine.state.mode === 'edit' && engine.state.actions[action]) {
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

	// Write changes when the tab is hidden (it may be discarded without unload on mobile),
	// and warn before leaving while they are still being written
	useEffect(() => {
		const onHide = () => {
			if (document.visibilityState === 'hidden') void engine.flush()
		}
		const onUnload = (e: BeforeUnloadEvent) => {
			void engine.flush()
			if (engine.hasPendingChanges) e.preventDefault()
		}
		document.addEventListener('visibilitychange', onHide)
		window.addEventListener('beforeunload', onUnload)
		return () => {
			document.removeEventListener('visibilitychange', onHide)
			window.removeEventListener('beforeunload', onUnload)
		}
	}, [])

	const noProject = !state.project && !restoring
	const projectsVisible = showProjects || noProject
	const workspaceRef = useRef<HTMLDivElement>(null)

	useLayoutEffect(() => {
		if (workspaceRef.current) workspaceRef.current.inert = projectsVisible
	}, [projectsVisible])

	return (
		<div className={`app${sidebar ? '' : ' no-sidebar'}${inspector ? '' : ' no-inspector'}${aiOpen ? ' has-ai' : ''}`}>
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
			{projectsVisible && (
				<ProjectsScreen
					closable={!noProject}
					dark={dark}
					onToggleTheme={onToggleTheme}
					onClose={() => setShowProjects(false)}
				/>
			)}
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
			<DialogHost />
			<Toasts />
			<DragPreview />
		</div>
	)
}

/** Focuses the circuit canvas, or the open document's first control. */
function skipToEditor(e: React.MouseEvent) {
	e.preventDefault()
	const main = document.querySelector<HTMLElement>('main.canvas-area')
	const target =
		main?.querySelector<HTMLElement>('canvas.editor-canvas:not(.hidden)') ??
		main?.querySelector<HTMLElement>('input, textarea, select, button, [tabindex="0"]') ??
		main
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
			return state.paused ? t('simulationPaused') : t('simulating')
		if (state.breadcrumbs.length > 1) return t('viewingSubCircuit')
		if (state.view === 'symbol') return t('editingSymbol')
		// The engine's tool hints name the Alt key like the desktop; Macs call it ⌥
		if (state.toolStatus) return isMac ? state.toolStatus.replace(/\bAlt\b/g, '⌥') : state.toolStatus
		if (state.selectionCount > 1) return t('itemsSelected', state.selectionCount)
		if (state.selectionCount === 1) {
			if (isWire) return touch ? t('wireSelectedTouch') : t('wireSelected')
			if (touch) return t('componentSelectedTouch')
			if (state.actions.rotateRight) return t('rotatableSelected')
			return t('componentSelected')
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
