package io.antarescircuit.jabbah.edit.properties

/** A file system path that can be edited with a file chooser in a property sheet. */
data class FilePath(val path: String) {
    override fun toString(): String = path
}
