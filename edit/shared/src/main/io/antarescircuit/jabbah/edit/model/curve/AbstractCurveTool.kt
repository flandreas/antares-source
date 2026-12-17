package io.antarescircuit.jabbah.edit.model.curve

import io.antarescircuit.jabbah.base.Status
import io.antarescircuit.jabbah.base.StatusType
import io.antarescircuit.jabbah.base.event.Button
import io.antarescircuit.jabbah.base.event.KeyEvent
import io.antarescircuit.jabbah.base.event.MouseEvent
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.graphics.Cursor
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Drawing
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.Tool
import io.antarescircuit.jabbah.edit.app.DrawingAppService
import io.antarescircuit.jabbah.edit.model.AbstractComponentTool
import io.antarescircuit.jabbah.edit.module.EditModule
import kotlin.properties.Delegates

/**
 * The distance (CSS pixels, or screen pixels on the desktop) the mouse must move while pressed to draw by dragging
 * instead of clicking. The web canvas reports no click beyond 4 pixels, so a press is either one or the other.
 */
private const val DRAG_DISTANCE = 6.0

abstract class AbstractCurveTool<T: AbstractCurveComponent>(
    editor: Editor,
    service: DrawingAppService = EditModule.drawingAppService,
    factory: () -> T,
    adder: (T) -> Component = { it }
) : AbstractComponentTool<T>(editor, service, factory, adder) {

    /** Holds the instantiated rectangle. Initialized in [mousePressed].*/
    protected var instance by Delegates.notNull<T>()
        private set

    /** The [Component] that is added to the [Drawing]. */
    private var addedComponent by Delegates.notNull<Component>()

    /** The number of times the user has clicked.*/
    private var clickedCount: Int = 0

    protected abstract val pointsCount: Int

    protected abstract fun createPoints(clickedLocation: Point2D, clickedCount: Int): List<Point2D>

    protected abstract fun createComponent(points: List<Point2D>): T

    protected abstract fun getStatusText(clickCount: Int): String

    protected abstract fun getMovedPointIndex(clickCount: Int): Int

    /** Where the mouse was pressed while no point was set yet: dragging from there sets the first and last point. */
    private var pressedAt: Point2D? = null

    private fun terminateTool() {
        clickedCount = 0
        pressedAt = null
        editor.toolDone()
    }

    /** Removes a curve whose points weren't all set yet: it was added to the drawing without an undoable command. */
    private fun discardUnfinished() {
        if (clickedCount in 1 until pointsCount) {
            editor.drawing.remove(addedComponent)
            editor.drawing.validate()
        }
        clickedCount = 0
        pressedAt = null
    }

    private fun snapped(x: Double, y: Double): Point2D = Point2D(x, y).add(editor.snapManager.snap(x, y))

    /** Sets the next point of the curve at [location]; the last one completes it. */
    private fun setNextPoint(location: Point2D) {
        clickedCount++
        if (clickedCount == 1) {
            instance = createComponent(createPoints(location, clickedCount))
            instance.filled = io.antarescircuit.jabbah.edit.model.ShapeDefaults.fillOpenShapes
            editor.view.selectionManager.deselectAll()
            addedComponent = getAddedComponent(instance)
            editor.drawing.add(addedComponent)
            editor.view.selectionManager.select(addedComponent)
            addedComponent.validate()
            Status.set(StatusType.Tool, getStatusText(clickedCount))
        } else if (clickedCount < pointsCount) {
            Status.set(StatusType.Tool, getStatusText(clickedCount))
            instance.points = createPoints(location, clickedCount)
        } else {
            addComponent(addedComponent)
            terminateTool()
        }
    }

    /** Moves the point that the next click sets, as a preview. */
    private fun movePreviewPoint(x: Double, y: Double) {
        if (clickedCount > 0) {
            instance.setPointAt(getMovedPointIndex(clickedCount), snapped(x, y))
            instance.validate()
        }
    }

    /** ---- [Tool] interface */

    override fun activate() {
        editor.view.setCursor(Cursor.CROSSHAIR)
        Status.set(StatusType.Tool, getStatusText(0))
    }

    override fun deactivate() {
        discardUnfinished()
        super.deactivate()
    }

    override fun mouseClicked(e: MouseEvent, x: Double, y: Double) {
        super.mouseClicked(e, x, y)
        if (e.button == Button.BUTTON1) setNextPoint(snapped(x, y))
    }

    override fun mousePressed(e: MouseEvent, x: Double, y: Double) {
        super.mousePressed(e, x, y)
        if (e.button == Button.BUTTON1 && clickedCount == 0) pressedAt = snapped(x, y)
    }

    override fun mouseDragged(e: MouseEvent, x: Double, y: Double) {
        super.mouseDragged(e, x, y)
        val start = pressedAt ?: return
        if (clickedCount == 0 && start.distance(x, y) * editor.view.zoomFactor / editor.view.devicePixelRatio > DRAG_DISTANCE) setNextPoint(start)
        movePreviewPoint(x, y)
    }

    override fun mouseReleased(e: MouseEvent, x: Double, y: Double) {
        super.mouseReleased(e, x, y)
        // A drag from the first point sets the last point where it ends; clicks then set the bends
        if (pressedAt != null && clickedCount == 1) setNextPoint(snapped(x, y))
        pressedAt = null
    }

    override fun mouseMoved(e: MouseEvent, x: Double, y: Double) {
        super.mouseMoved(e, x, y)
        movePreviewPoint(x, y)
    }

    override fun keyPressed(e: KeyEvent) {
        if (e.key == KeyEvent.VK_ESCAPE) {
            discardUnfinished()
            editor.toolDone()
        }
    }
}