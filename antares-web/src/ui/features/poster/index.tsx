// Posters: a printable overview of the project's circuits (desktop: CreatePosterAction, PosterViewerSwing).
import { LayoutGrid } from 'lucide-react'
import { dialogs } from '../../Dialogs'
import { projectMenuActions, register } from '../registry'
import { PosterDialog, posterOptions } from './PosterDialog'
import './poster.css'

register(projectMenuActions, (a) => a.label, {
	label: 'Create poster…',
	icon: <LayoutGrid size={15} />,
	enabled: (state) => !!state.project,
	run: async () => {
		const options = await posterOptions()
		if (options) void dialogs.custom<null>((done) => <PosterDialog options={options} onClose={() => done(null)} />)
	},
})
