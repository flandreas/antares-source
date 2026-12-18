import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { updates } from './core/updates'
import { loadLanguage } from './i18n'
import { App, boot } from './ui/App'
import { installTabListKeyboard } from './ui/a11y'
import './ui/features'
import './styles/tokens.css'
import './styles/app.css'

// Lets the editor start offline once it was loaded, and brings new versions; first, as it may switch to a new one
updates.register()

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
