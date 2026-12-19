package io.antarescircuit.antares.module

import io.antarescircuit.antares.AntaresApplication
import io.antarescircuit.antares.view.AntaresLibraryFactory
import io.antarescircuit.antares.view.container.DigitalContainerEditor
import io.antarescircuit.antares.view.module.AntaresViewModule
import io.antarescircuit.antares.web.WebPersistence
import io.antarescircuit.jabbah.app.ApplicationVersion
import io.antarescircuit.jabbah.base.AbstractModule
import io.antarescircuit.jabbah.base.DataLocation
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.module.DrawModule
import io.antarescircuit.jabbah.edit.module.EditModuleJs
import io.antarescircuit.jabbah.edit.auth.Authorizer
import io.antarescircuit.jabbah.edit.auth.Operation
import io.antarescircuit.jabbah.graph.draw.ImageLoaderJs
import io.antarescircuit.jabbah.graph.library.Library
import io.antarescircuit.jabbah.graph.project.Project
import io.antarescircuit.jabbah.graph.library.LibraryManagementService
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.library.dictionary.LibraryDictionaryService
import io.antarescircuit.jabbah.graph.model.module.GraphModelModule
import io.antarescircuit.jabbah.graph.model.nonvolatile.EmptyNonVolatileService
import io.antarescircuit.jabbah.graph.project.ProjectManagementService
import io.antarescircuit.jabbah.graph.project.ProjectModule
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule

internal expect fun installDefaultAkrabPersistence(akrabUrl: String)

/**
 * Module definition of the [io.antarescircuit.antares] module for web platforms (JS and WasmJs).
 */
object AntaresModuleJs : AbstractModule() {

    val CODE_VERSION = ApplicationVersion("2.6.0")
    val DATA_VERSION = ApplicationVersion("2.5.0")

    /** If set before initialization, libraries and projects are stored in the browser instead of an Akrab server. */
    var persistence: WebPersistence? = null

    override fun initialize() {
        EditModuleJs.require()

        LibraryModule.DEF_LIBRARY_UUID = AntaresApplication.DEF_LIBRARY_UUID

        AntaresViewModule.require()

        val akrabUrl = BaseModule.properties.getString(
            DataLocation.PROP_SERVER_URL)

        DrawModule.imageLoader = ImageLoaderJs()

        LibraryModule.libraryFactory = AntaresLibraryFactory()

        val web = persistence
        GraphModelModule.nonVolatileService = web?.nonVolatile ?: EmptyNonVolatileService()
        if (web != null) {
            LibraryModule.systemLibraryPersistenceService = web.systemLibraries
            LibraryModule.systemLibraryDictionaryService = LibraryDictionaryService(web.systemDictionary)
            LibraryModule.userLibraryPersistenceService = web.userLibraries
            LibraryModule.userLibraryDictionaryService = LibraryDictionaryService(web.userDictionary)
            ProjectModule.projectLibraryPersistenceService = web.projects
            ProjectModule.projectDictionaryService = LibraryDictionaryService(web.projectDictionary)
            GraphViewModule.containerEditorFactory = { dv1, dv2 -> DigitalContainerEditor(dv1, dv2) }
            // Everything in this browser belongs to its one user: projects and libraries keep the author they were
            // imported with (e.g. from the desktop), and can be edited anyway
            Authorizer.authorize().currentUser().to(Operation.Change).data { it is Project || (it is Library && !it.isSystem) }
        } else {
            installDefaultAkrabPersistence(akrabUrl)
        }

        LibraryModule.libraryManagementService = LibraryManagementService()

        ProjectModule.projectManagementService = ProjectManagementService(newMetaGraphNameTranslationKey = "graph.name.unknown")

        loadTranslations()
    }

    override fun resetDependencies() {
        EditModuleJs.reset()
        AntaresViewModule.reset()
    }

    private fun loadTranslations() {
        Translations.addKey("execution.action.execute.name", "Simulate")
        Translations.addKey("execution.action.start.desc", "Start simulation")
        Translations.addKey("execution.action.stop.desc", "Stop simulation")
        Translations.addKey("execution.action.speed.name", "Simulation Speed")
        Translations.addKey("execution.systemSpeedCategory.use", "Use")
        Translations.addKey("execution.systemSpeedCategory.observe", "Observe")
        Translations.addKey("execution.systemSpeedCategory.explore", "Explore")
        Translations.addKey("graph.desktop.name", "Desktop")
        Translations.addKey("library.savable.prefix", "Library Element")
        Translations.addKey("library.library.name", "Library")
        Translations.addKey("project.project.name", "Project")
    }
}
