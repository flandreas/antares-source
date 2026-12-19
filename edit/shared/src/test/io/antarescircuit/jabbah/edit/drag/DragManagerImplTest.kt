package io.antarescircuit.jabbah.edit.drag

import io.antarescircuit.jabbah.base.event.KeyEvent
import io.antarescircuit.jabbah.base.event.Modifier
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.edit.AbstractEditIntegrationTest
import io.antarescircuit.jabbah.edit.model.rectangle.RectangleComponent
import io.antarescircuit.jabbah.edit.module.EditModule
import kotlin.test.Test
import kotlin.test.assertEquals

class DragManagerImplTest : AbstractEditIntegrationTest() {

	@Test
	fun shouldDrag() {
		val rect = RectangleComponent(shape = Rectangle2D(10, 10, 20, 20))
		EditModule.drawingAppService.add(rect, editor.view)

		// Drag by 80/80. Grid snap distance is 10 by default.
		driver.mouseMoveTo(20, 20)
		driver.pressMouseAt(20, 20)
		driver.dragMouseTo(100, 100)
		driver.releaseMouseAt(100, 100)

		val newRect = editor.drawing.drawables.first() as RectangleComponent

		assertEquals(Point2D(90, 90), newRect.location)
	}

	@Test
	fun shouldRegisterTheMoveDoneWhenTheSelectionChangesDuringTheDrag() {
		val rect = RectangleComponent(shape = Rectangle2D(10, 10, 20, 20))
		EditModule.drawingAppService.add(rect, editor.view)
		editor.commandManager.reset()

		driver.mouseMoveTo(20, 20)
		driver.pressMouseAt(20, 20)
		driver.dragMouseTo(50, 50)
		// E.g. something else deselects while the button is still down
		editor.view.selectionManager.deselectAll()
		driver.dragMouseTo(100, 100)
		driver.releaseMouseAt(100, 100)
		assertEquals(Point2D(90, 90), editor.drawing.drawables.first().location)

		editor.commandManager.undo()
		editor.commandManager.redo()
		assertEquals(Point2D(90, 90), editor.drawing.drawables.first().location)
	}

	@Test
	fun shouldIgnoreArrowKeysWhileDragging() {
		EditModule.drawingAppService.add(RectangleComponent(shape = Rectangle2D(10, 10, 20, 20)), editor.view)
		editor.commandManager.reset()

		driver.mouseMoveTo(20, 20)
		driver.pressMouseAt(20, 20)
		driver.dragMouseTo(50, 50)
		driver.pressKey(KeyEvent.VK_RIGHT)
		driver.releaseKey(KeyEvent.VK_RIGHT)
		driver.dragMouseTo(100, 100)
		driver.releaseMouseAt(100, 100)
		assertEquals(Point2D(90, 90), editor.drawing.drawables.first().location)

		editor.commandManager.undo()
		assertEquals(Point2D(10, 10), editor.drawing.drawables.first().location)
		editor.commandManager.redo()
		assertEquals(Point2D(90, 90), editor.drawing.drawables.first().location)
	}

	@Test
	fun shouldDragHorizontally() {
		val rect = RectangleComponent(shape = Rectangle2D(10, 10, 20, 20))
		EditModule.drawingAppService.add(rect, editor.view)

		// Drag by 30/10, which must result in pure horizontal drag
		driver.mouseMoveTo(20, 20)
		driver.pressMouseAt(20, 20)
		driver.dragMouseTo(50, 30, Modifier.Shift.mask)
		driver.releaseMouseAt(50, 30)

		val newRect = editor.drawing.drawables.first() as RectangleComponent

		assertEquals(Point2D(40, 10), newRect.location)
	}

	@Test
	fun shouldDragVertically() {
		val rect = RectangleComponent(shape = Rectangle2D(10, 10, 20, 20))
		EditModule.drawingAppService.add(rect, editor.view)

		// Drag by 10/30, which must result in pure vertical drag
		driver.mouseMoveTo(20, 20)
		driver.pressMouseAt(20, 20)
		driver.dragMouseTo(30, 50, Modifier.Shift.mask)
		driver.releaseMouseAt(30, 50)

		val newRect = editor.drawing.drawables.first() as RectangleComponent

		assertEquals(Point2D(10, 40), newRect.location)
	}

	@Test
	fun shouldChangeOrthogonalityUponKeyPress() {
		val rect = RectangleComponent(shape = Rectangle2D(10, 10, 20, 20))
		EditModule.drawingAppService.add(rect, editor.view)
		val newRect = editor.drawing.drawables.first() as RectangleComponent

		// Drag by 80/40. Grid snap distance is 10 by default.
		driver.mouseMoveTo(20, 20)
		driver.pressMouseAt(20, 20)
		driver.dragMouseTo(100, 60)
		assertEquals(Point2D(90, 50), newRect.location)

		driver.pressKey(KeyEvent.VK_SHIFT)
		assertEquals(Point2D(90, 10), newRect.location)

		driver.releaseKey(KeyEvent.VK_SHIFT)
		assertEquals(Point2D(90, 50), newRect.location)
	}

	@Test
	fun shouldCancelDragWithEscape() {
		val rect = RectangleComponent(shape = Rectangle2D(10, 10, 20, 20))
		EditModule.drawingAppService.add(rect, editor.view)
		val newRect = editor.drawing.drawables.first() as RectangleComponent

		driver.mouseMoveTo(20, 20)
		driver.pressMouseAt(20, 20)
		driver.dragMouseTo(100, 100)
		driver.pressKey(KeyEvent.VK_ESCAPE)
		assertEquals(Point2D(10, 10), newRect.location)

		// The rest of the drag is ignored until the button is released
		driver.dragMouseTo(120, 120)
		driver.releaseMouseAt(120, 120)
		assertEquals(Point2D(10, 10), (editor.drawing.drawables.first() as RectangleComponent).location)
		assertEquals(1, editor.view.selectionManager.selectionCount)
	}

	@Test
	fun shouldClearSelectionWithEscape() {
		EditModule.drawingAppService.add(RectangleComponent(shape = Rectangle2D(10, 10, 20, 20)), editor.view)
		assertEquals(1, editor.view.selectionManager.selectionCount)

		driver.pressKey(KeyEvent.VK_ESCAPE)
		assertEquals(0, editor.view.selectionManager.selectionCount)
	}

	@Test
	fun shouldMoveByLargeStepWithShiftArrow() {
		EditModule.drawingAppService.add(RectangleComponent(shape = Rectangle2D(10, 10, 20, 20)), editor.view)

		driver.pressKey(KeyEvent.VK_RIGHT)
		assertEquals(Point2D(20, 10), (editor.drawing.drawables.first() as RectangleComponent).location)
		driver.pressKey(KeyEvent.VK_RIGHT, Modifier.Shift.mask)
		assertEquals(Point2D(120, 10), (editor.drawing.drawables.first() as RectangleComponent).location)
	}
}
