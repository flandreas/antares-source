// The German catalogs of all UI areas (see ../index.ts): those of the page shell (start.ts) load before the UI
// renders, the editor's (editor.ts) with its code.
import editor from './editor'
import start from './start'

export default { ...start, ...editor }
