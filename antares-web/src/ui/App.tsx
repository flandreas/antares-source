// The page's shell: starts the engine, shows the projects screen, and loads the editor (Editor.tsx) in the background,
// so that the first screen needs only a small part of the code.
import { useCallback, useEffect, useRef, useState } from 'react'
import { AlertTriangle } from 'lucide-react'
import { engine } from '../core/engine'
import { updates } from '../core/updates'
import { DialogHost, dialogs } from './Dialogs'
import { readThemePreference, storedConnectMethod, storeThemePreference, type ThemePreference } from './preferenceStore'
import { ProjectsScreen } from './Projects'
import { Toasts } from './Toasts'
import { applyReducedMotion } from './features/simulation/api'
import { AntaresMark } from './AntaresMark'
import { useEditorState, useMediaQuery } from './hooks'
import { lastPlace, placeFromUrl } from './places'
import { loadEditor, useEditorModule, whenIdle } from './editorLoader'
import type { EditorProps } from './Editor'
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
			// Reopening the last place needs the editor at once: its code loads while the engine starts
			if ((placeFromUrl() ?? lastPlace()) !== null) loadEditor()
			const theme = readThemePreference()
			const dark = theme === 'dark' || (theme === 'system' && window.matchMedia('(prefers-color-scheme: dark)').matches)
			// Failures are shown once the App handles the same promise
			engine
				.start(dark)
				.catch(() => {})
				.finally(() => updates.registerWorker())
		} else updates.registerWorker()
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
		// A tab that waited and never edited only goes on waiting
		engine.tabLock.onLost = () => setStatus((s) => (s === 'busy' ? s : 'moved'))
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
		<Shell
			dark={dark}
			theme={themePref}
			systemDark={systemDark}
			onThemeChange={changeTheme}
			onToggleTheme={() => changeTheme(dark ? 'light' : 'dark')}
		/>
	)
}

/**
 * The started editor: the projects screen, and the editor behind it once its code is there. The editor's code loads
 * right away when the last place is reopened, otherwise when the browser is idle after the projects screen showed.
 */
function Shell(props: Pick<EditorProps, 'dark' | 'theme' | 'systemDark' | 'onThemeChange' | 'onToggleTheme'>) {
	const state = useEditorState()
	const editor = useEditorModule()
	const [showProjects, setShowProjects] = useState(false)
	// While the last place is being reopened, the project picker must not flash up
	const [restoring, setRestoring] = useState(() => (placeFromUrl() ?? lastPlace()) !== null)
	const [layout, setLayout] = useState('')

	useEffect(() => {
		if (restoring) loadEditor()
		else return whenIdle(loadEditor)
		// eslint-disable-next-line react-hooks/exhaustive-deps
	}, [])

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

	const onLayout = useCallback((className: string) => setLayout(className), [])

	if (editor instanceof Error) return <Failure message={editor.message} started={false} />
	const Editor = editor?.Editor
	const noProject = !state.project && !restoring
	const projectsVisible = showProjects || noProject
	// Reopening the last place shows the editor, which is still loading
	if (!Editor && !projectsVisible) return <Splash />
	return (
		<div className={`app${layout}`}>
			{Editor ? (
				<Editor
					{...props}
					projectsVisible={projectsVisible}
					setShowProjects={setShowProjects}
					restoring={restoring}
					setRestoring={setRestoring}
					onLayout={onLayout}
				/>
			) : null}
			{projectsVisible && (
				<ProjectsScreen
					closable={!noProject}
					dark={props.dark}
					onToggleTheme={props.onToggleTheme}
					onClose={() => setShowProjects(false)}
				/>
			)}
			<DialogHost />
			<Toasts />
		</div>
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

