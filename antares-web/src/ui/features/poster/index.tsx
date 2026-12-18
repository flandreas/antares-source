// Posters: a printable overview of the project's circuits (desktop: CreatePosterAction, PosterViewerSwing).
import { LayoutGrid } from 'lucide-react'
import { dialogs } from '../../Dialogs'
import { exportMenuActions, register } from '../registry'
import { t } from '../../../i18n/en/export'
import './poster.css'

// The label is a getter and the action is keyed without it: messages can't be looked up while modules load
register(exportMenuActions, (a) => a.id, {
	id: 'poster',
	get label() {
		return t('createPoster')
	},
	icon: <LayoutGrid size={15} />,
	scope: 'project',
	enabled: (state) => !!state.project,
	run: async function createPoster() {
		const { PosterDialog, posterOptions } = await import('./PosterDialog')
		await dialogs.unique<null>('poster', async () => {
			const options = await posterOptions()
			if (!options) return null
			return (done) => <PosterDialog options={options} onClose={() => done(null)} />
		})
	},
})
