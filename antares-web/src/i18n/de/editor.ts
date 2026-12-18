// The German catalogs of the editor (see ../index.ts), loaded with the editor's code.
import canvas from './canvas'
import documents from './documents'
import inspector from './inspector'
import menus from './menus'
import preferences from './preferences'
import simulation from './simulation'
import tools from './tools'

export default { menus, canvas, inspector, ...simulation, ...documents, ...tools, preferences }
