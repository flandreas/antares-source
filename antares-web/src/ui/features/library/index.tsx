// Project structure, project/library properties and user libraries.
import { BookMarked, Settings2 } from 'lucide-react'
import { projectMenuActions, register } from '../registry'
import { showLibraryManager } from './LibraryManager'
import { showProperties } from './PropertiesDialog'
import { t } from '../../../i18n/en/library'
import './library.css'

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
