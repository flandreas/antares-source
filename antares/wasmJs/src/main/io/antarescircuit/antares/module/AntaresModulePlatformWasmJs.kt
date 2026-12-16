package io.antarescircuit.antares.module

internal actual fun installDefaultAkrabPersistence(akrabUrl: String) {
    throw UnsupportedOperationException("Akrab REST persistence is only supported on Kotlin/JS; set AntaresModuleJs.persistence instead.")
}
