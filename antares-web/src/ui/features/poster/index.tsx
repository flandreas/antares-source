// Posters: a printable overview of the project's circuits (desktop: CreatePosterAction, PosterViewerSwing).
import { LayoutGrid } from 'lucide-react'
import { dialogs } from '../../Dialogs'
import { exportMenuActions, register } from '../registry'
import './poster.css'

register(exportMenuActions, (a) => a.label, {
	label: 'Create poster…',
	icon: <LayoutGrid size={15} />,
	scope: 'project',
	enabled: (state) => !!state.project,
	run: async () => {
		const { PosterDialog, posterOptions } = await import('./PosterDialog')
		await dialogs.unique<null>('poster', async () => {
			const options = await posterOptions()
			if (!options) return null
			return (done) => <PosterDialog options={options} onClose={() => done(null)} />
		})
	},
})
