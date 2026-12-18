import { useEffect } from 'react'
import { Type } from 'lucide-react'
import { isTypingTarget } from '../../hooks'
import { MenuButton, type MenuEntry } from '../../Menu'
import { truthTableApi, useNotation } from './api'
import { t } from '../../../i18n/en/truthtableEditor'

/**
 * Undo/redo of document edits with Mod+Z / Mod+Shift+Z (and Mod+Y). The editor's own undo action is bound to the
 * circuit view, so documents handle the shortcuts themselves, ahead of the global keyboard handler.
 */
export function useDocumentUndo() {
	useEffect(() => {
		const onKey = (e: KeyboardEvent) => {
			if (!(e.metaKey || e.ctrlKey) || e.altKey || isTypingTarget(e.target) || document.querySelector('.dialog-backdrop')) return
			const key = e.key.toLowerCase()
			if (key !== 'z' && key !== 'y') return
			e.preventDefault()
			e.stopPropagation()
			if (key === 'y' || e.shiftKey) truthTableApi.redo()
			else truthTableApi.undo()
		}
		window.addEventListener('keydown', onKey, true)
		return () => window.removeEventListener('keydown', onKey, true)
	}, [])
}

/** The notation of generated expressions (the desktop's expression preferences). */
export function NotationMenu() {
	const n = useNotation()
	const entries = (): MenuEntry[] => {
		if (!n) return []
		return [
			{ heading: t('notation') },
			...n.choices.map(
				(c): MenuEntry => ({
					label: c.label,
					checked: c.id === n.notation,
					onSelect: () => truthTableApi.setNotation(c.id, n.omitAnd, n.andParenthesis),
				}),
			),
			'separator',
			{
				label: t('omitAnd'),
				checked: n.omitAnd,
				onSelect: () => truthTableApi.setNotation(n.notation, !n.omitAnd, n.andParenthesis),
			},
			{
				label: t('andParenthesis'),
				checked: n.andParenthesis,
				onSelect: () => truthTableApi.setNotation(n.notation, n.omitAnd, !n.andParenthesis),
			},
		]
	}
	return (
		<MenuButton entries={entries} className="btn btn-sm btn-ghost" title={t('notationTitle')} align="right">
			<Type size={14} /> {t('notation')}
		</MenuButton>
	)
}
