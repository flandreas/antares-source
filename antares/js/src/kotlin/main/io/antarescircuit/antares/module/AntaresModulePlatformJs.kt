package io.antarescircuit.antares.module

import io.antarescircuit.jabbah.graph.library.Akrab2RestProjectPersistenceServiceJs
import io.antarescircuit.jabbah.graph.library.Akrab2RestSystemLibraryPersistenceServiceJs
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.library.dictionary.Akrab2RestLibraryDictionaryPersistenceService
import io.antarescircuit.jabbah.graph.library.dictionary.LibraryDictionaryService
import io.antarescircuit.jabbah.graph.project.ProjectModule

internal actual fun installDefaultAkrabPersistence(akrabUrl: String) {
    LibraryModule.systemLibraryPersistenceService = Akrab2RestSystemLibraryPersistenceServiceJs(akrabUrl)
    LibraryModule.systemLibraryDictionaryService = LibraryDictionaryService(Akrab2RestLibraryDictionaryPersistenceService(akrabUrl))
    ProjectModule.projectLibraryPersistenceService = Akrab2RestProjectPersistenceServiceJs(akrabUrl)
}
