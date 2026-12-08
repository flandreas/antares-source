package io.antarescircuit.antares.model

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.graph.model.OutputPort

/**
 * Represents the supported annotation to be used for digital [OutputPort]s
 */
enum class OutputAnnotation(val customName: String) {
    NONE("none"),
    TRI_STATE("triState"),
    MASTER_SLAVE("masterSlave");

    companion object {

        fun withName(customName: String): OutputAnnotation =
            entries.firstOrNull { it.customName == customName }
                ?: throw IllegalArgumentException("unknown OutputAnnotation $customName")

        fun ofMasterSlave(masterSlave: Boolean): OutputAnnotation =
            if (masterSlave) MASTER_SLAVE else NONE
    }

    override fun toString(): String =
        when(this) {
            NONE -> Translations.getString("element.property.OutputAnnotation.none")
            TRI_STATE -> Translations.getString("element.property.OutputAnnotation.triState")
            MASTER_SLAVE -> Translations.getString("element.property.OutputAnnotation.masterSlave")
        }
}
