package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.graphics.dragEventTypes

open class DragTargetHandler {

    open fun onDragEnter(event: WebDragEvent, viewLocation: Point2D) { }

    open fun onDragOver(event: WebDragEvent, viewLocation: Point2D) { }

    open fun onDrop(event: WebDragEvent, viewLocation: Point2D) { }

    open fun onDragLeave(event: WebDragEvent) { }

    companion object {
        fun dataTransferTypes(event: WebDragEvent): List<String> = dragEventTypes(event)
    }
}
