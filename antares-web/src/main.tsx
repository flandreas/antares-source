import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { loadLanguage } from './i18n'
import { App, boot } from './ui/App'
import { installTabListKeyboard } from './ui/a11y'
import './ui/features'
import './styles/tokens.css'
import './styles/app.css'

// The engine downloads and starts while the UI's language loads and React renders the first time
void boot()

void loadLanguage().then(() =>
	createRoot(document.getElementById('root')!).render(
		<StrictMode>
			<App />
		</StrictMode>,
	),
)

installTabListKeyboard()

// Safari ignores touch-action for pinch zoom (see app.css): only the canvas zooms, never the whole page
document.addEventListener('gesturestart', (e) => e.preventDefault())

// Lets the editor start offline once it was loaded (not in development, where files change all the time)
if (import.meta.env.PROD && 'serviceWorker' in navigator) {
	window.addEventListener('load', () => {
		navigator.serviceWorker.register('/sw.js').catch((e: unknown) => console.warn('Offline support is unavailable:', e))
	})
}
