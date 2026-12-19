// Dialogs of the library feature that are loaded when first opened.
import { lazyComponent } from '../registry'

/** Shows the properties of the open project or library. */
export const showProperties = () => import('./PropertiesDialog').then((m) => m.showProperties())

/** The libraries used by the open project. */
export const LibrariesDialog = lazyComponent(() => import('../../Libraries').then((m) => m.LibrariesDialog))
