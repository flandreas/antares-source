// The AI circuit assistant (desktop: ShowAiChatAction, AiChatPanelSwing): a chat panel docked next to the circuit,
// toggled from the Tools menu or with Mod+Alt+A.
import { MessageSquareText } from 'lucide-react'
import { matches } from '../../commands'
import { appMenuContributions, lazyComponent, register, shortcutDocs } from '../registry'
import { chat, useChat } from './chat'
import { t } from '../../../i18n/en/ai'
import './ai.css'

const SHORTCUT = 'Mod+Alt+A'

export const AiChatPanel = lazyComponent(() => import('./AiChatPanel').then((m) => m.AiChatPanel), 'ai-panel')
export const useAiOpen = () => useChat().open

register(appMenuContributions.tools, (c) => c.id, {
	id: 'ai',
	entries: () => [
		{
			label: chat.state.open ? t('hide') : t('show'),
			icon: <MessageSquareText size={15} />,
			shortcut: SHORTCUT,
			onSelect: () => chat.toggle(),
		},
	],
})

const onKey = (e: KeyboardEvent) => {
	if (matches(e, SHORTCUT) && !document.querySelector('.dialog-backdrop, .projects-home')) {
		e.preventDefault()
		chat.toggle()
	}
}
window.addEventListener('keydown', onKey)
import.meta.hot?.dispose(() => window.removeEventListener('keydown', onKey))

// Keyed without the label, which can't be looked up while modules load
register(shortcutDocs, (d) => `${d.group}/${d.keys}`, {
	group: 'Tools',
	get label() {
		return t('toggle')
	},
	keys: SHORTCUT,
})
