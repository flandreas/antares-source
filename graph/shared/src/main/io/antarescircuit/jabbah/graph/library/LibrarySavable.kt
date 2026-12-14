package io.antarescircuit.jabbah.graph.library

import io.antarescircuit.jabbah.app.ApplicationDataViewController
import io.antarescircuit.jabbah.app.Savable
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.event.EventBus
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.edit.model.ComponentMessage
import io.antarescircuit.jabbah.edit.model.ComponentMessageType
import io.antarescircuit.jabbah.graph.MetaGraph

/**
 * Saves the edited [MetaGraph] of a [ContainerLibraryElement] in the containing [LibraryDirectory].
 */
open class LibrarySavable(
	element: ContainerLibraryElement,
	private val eventBus: EventBus = BaseModule.eventBus
) : AbstractContainerLibraryElementSavable(element) {

	/** ---- [Savable] */

	override val description: String get() = "${Translations.getString("graph.savable.prefix")} \"${element.name.value}\""

	override fun open(): Boolean {
		if (element.library == null) {
			// Library has been disposed in the meantime
			if (LibraryModule.libraryHolder.l == null) {
				return false
			}
			LibraryModule.libraryHolder.getContainerLibraryElement(element.uuid)?.let {
				eventBus.post(OpenContainerLibraryElementRequest(it))
				return true
			}
		}

		eventBus.post(OpenContainerLibraryElementRequest(element))
		return true
	}

    override fun save(appDataViewController: ApplicationDataViewController): Boolean {
        val library = element.library
        if (library == null) {
            eventBus.post(
                ComponentMessage(
                    type = ComponentMessageType.Error,
                    source = null,
                    messageKey = "graph.action.cannotSaveDetached.msg",
                ),
            )
            return false
        }
        val data = appDataViewController.data!!
        library.libraryService.updateContainerLibraryElement(library, data.content as MetaGraph, element, doClone = true)
        appDataViewController.data = data.withSavable(this)
        return true
    }

	/** ---- [Any] */

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is LibrarySavable &&
            element.library != null && other.element.library != null &&
            element.uuid == other.element.uuid
    }

    override fun hashCode(): Int = element.uuid.hashCode()
}
