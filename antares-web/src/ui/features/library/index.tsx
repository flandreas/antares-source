// Project structure, project/library properties and user libraries.
import { BookMarked, Settings2 } from 'lucide-react'
import { lazyComponent, projectMenuActions, register } from '../registry'
import { showLibraryManager } from './LibraryManager'
import { t } from '../../../i18n/en/library'
import './library.css'

/** Shows the properties of the open project or library; the dialog's code is loaded when needed. */
export const showProperties = () => import('./PropertiesDialog').then((m) => m.showProperties())

/** The libraries used by the open project, loaded when needed. */
export const LibrariesDialog = lazyComponent(() => import('../../Libraries').then((m) => m.LibrariesDialog))

register(
	projectMenuActions,
	(a) => a.id,
	{
		id: 'projectProperties',
		get label() {
			return t('projectProperties')
		},
		icon: <Settings2 size={15} />,
		enabled: (s) => !!s.project,
		run: showProperties,
	},
	{
		id: 'libraries',
		get label() {
			return t('yourLibraries')
		},
		icon: <BookMarked size={15} />,
		enabled: () => true,
		run: () => void showLibraryManager(),
	},
)
