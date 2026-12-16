package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.graphics.dragEventTypes
import org.w3c.dom.DragEvent

open class DragTargetHandler {

    open fun onDragEnter(event: DragEvent, viewLocation: Point2D) { }

    open fun onDragOver(event: DragEvent, viewLocation: Point2D) { }

    open fun onDrop(event: DragEvent, viewLocation: Point2D) { }

    open fun onDragLeave(event: DragEvent) { }

    companion object {
        fun dataTransferTypes(event: DragEvent): List<String> = dragEventTypes(event)
    }
}
