package io.antarescircuit.jabbah.base

import io.antarescircuit.jabbah.base.JsExportable

/**
 * Universal unique ID.
 */
@JsExportable
data class UUID(val id: String) {
    override fun toString() = id
}