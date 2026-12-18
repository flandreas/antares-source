// The German catalogs of all UI areas (see ../index.ts); loaded as one chunk when the UI is German.
import documents from './documents'
import preferences from './preferences'
import projects from './projects'
import shell from './shell'
import simulation from './simulation'
import tools from './tools'

export default { ...shell, ...projects, ...simulation, ...documents, ...tools, preferences }
