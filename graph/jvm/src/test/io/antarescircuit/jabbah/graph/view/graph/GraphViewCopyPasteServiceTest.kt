package io.antarescircuit.jabbah.graph.view.graph

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.graphics.PredefinedColorIdentity
import io.antarescircuit.jabbah.draw.graphics.PredefinedColorRepository
import io.antarescircuit.jabbah.edit.model.rectangle.RectangleComponent
import io.antarescircuit.jabbah.edit.model.text.LabelComponent
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.edit.DrawingViewMockBuilder
import io.antarescircuit.jabbah.graph.TestLibraryBuilder
import io.antarescircuit.jabbah.graph.container.ContainerDrawing
import io.antarescircuit.jabbah.graph.container.OriginIndicator
import io.antarescircuit.jabbah.graph.library.*
import io.antarescircuit.jabbah.graph.model.Vertice
import io.antarescircuit.jabbah.graph.model.vertice.GraphInputImpl
import io.antarescircuit.jabbah.graph.view.GraphViewBuilder
import io.antarescircuit.jabbah.graph.view.GraphViewTestRule
import io.antarescircuit.jabbah.graph.view.TestGraphPortView
import io.antarescircuit.jabbah.graph.view.net.netview.NetViewStyle
import io.antarescircuit.jabbah.graph.view.vertice.SubGraphVerticeView
import io.antarescircuit.jabbah.graph.view.vertice.TestVerticeView
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class GraphViewCopyPasteServiceTest {

	private val service = GraphViewCopyPasteService()

	@BeforeTest
	fun setup() {
		GraphViewTestRule.configure()
		LibraryModule.userLibraryPersistenceService = MemoryLibraryPersistenceService()
		LibraryModule.libraryHolder.l = LibraryImpl(TranslatableText("test"))
	}

	@Test
	fun shouldCopyPasteInGraphView() {
		val builder = GraphViewBuilder<Boolean>()
		val view = DrawingViewMockBuilder().withDrawing(builder.graphView)
		val vv1 = TestVerticeView()
		val vv2 = TestVerticeView()
		builder.addVerticeView(vv1)
		builder.addVerticeView(vv2)

		val contents = service.copy(listOf(vv2.id), builder.graphView)
		service.paste(contents, view.build(), Point2D(10, 10))

		assertEquals(3, builder.graphView.drawables.size)
	}

	@Test
	fun shouldCopyPasteInContainerDrawing() {
		val drawing = ContainerDrawing()
		val view = DrawingViewMockBuilder().withDrawing(drawing)
		val comp1 = RectangleComponent()
		val comp2 = RectangleComponent()
		drawing.add(comp1)
		drawing.add(comp2)

		val contents = service.copy(listOf(comp2.id), drawing)
		service.paste(contents, view.build(), Point2D(10, 10))

		assertEquals(3, drawing.drawables.size)
	}

	@Test
	fun shouldCopyPasteLabelComponent() {
		val drawing = ContainerDrawing()
		val view = DrawingViewMockBuilder().withDrawing(drawing)
		val comp1 = RectangleComponent()
		val label = LabelComponent("bla")
		drawing.add(comp1).add(label)

		val contents = service.copy(listOf(label.id), drawing)
		service.paste(contents, view.build(), Point2D(10, 10))

		assertEquals(3, drawing.drawables.size)
		assertEquals("bla", (drawing.get(0) as LabelComponent).text.getTranslation())
	}

	@Test
	fun shouldNotCopyOriginIndicator() {
		val drawing = ContainerDrawing()
		val view = DrawingViewMockBuilder().withDrawing(drawing)
		val rect = RectangleComponent()
		val indicator = OriginIndicator()
		drawing.add(rect).add(indicator)

		val contents = service.copy(listOf(rect.id, indicator.id), drawing)
		service.paste(contents, view.build(), Point2D(10, 10))

		assertEquals(3, drawing.drawables.size)
	}

	@Test
	fun shouldCopyPasteNetViewProperties() {
		val builder = GraphViewBuilder<Boolean>()
		val view = DrawingViewMockBuilder().withDrawing(builder.graphView)
		val vv1 = TestVerticeView()
		val vv2 = TestVerticeView()
		builder.addVerticeView(vv1)
		builder.addVerticeView(vv2)
		val ev = builder.connect(vv1, vv2)
		ev.netView!!.style = NetViewStyle.BLOCK
		ev.netView!!.customColor = PredefinedColorRepository.withIdentity(PredefinedColorIdentity.Blue)

		val contents = service.copy(listOf(ev.id), builder.graphView)
		service.paste(contents, view.build(), Point2D(10, 10))

		assertEquals(2, builder.graphView.netViewsCount)

		val newEv = builder.graphView.getEdgeViews().first()
		assertEquals(NetViewStyle.BLOCK, newEv.netView!!.style)
		assertEquals(PredefinedColorRepository.withIdentity(PredefinedColorIdentity.Blue), newEv.netView!!.customColor)
	}

	/** Regression test for GitHub bug #426. */
	@Test
	fun shouldCopyPasteSubGraphVerticeViewWithEditedSymbol() {
		val builder = GraphViewBuilder<Boolean>()
		val view = DrawingViewMockBuilder().withDrawing(builder.graphView)

		val libraryElement = createMetaGraph()
		val vv = libraryElement.getNewInstance<Vertice>() as SubGraphVerticeView
		builder.addVerticeView(vv)

		// Edit ContainerDrawing
		val containerDrawing = vv.getEditableContainerDrawing()
		containerDrawing.add(LabelComponent("Hello"))
		vv.setEditedContainerDrawing(containerDrawing)

		val contents = service.copy(listOf(vv.id), builder.graphView)

		// The bug #425 threw an IllegalArgumentException
		service.paste(contents, view.build(), Point2D(10, 10))
	}

	@Test
	fun shouldAdjustGraphPortName() {
		val builder = GraphViewBuilder<Boolean>()
		val view = DrawingViewMockBuilder().withDrawing(builder.graphView)
		val input = TestGraphPortView<Boolean>(model = GraphInputImpl(name = "Test"))
		builder.add(input)

		val contents = service.copy(listOf(input.id), builder.graphView)

		service.paste(contents, view.build(), Point2D(10, 10))
		var newInput = builder.graphView.drawables.first() as TestGraphPortView<*>
		assertEquals("Test2", newInput.model.name)

		service.paste(contents, view.build(), Point2D(10, 10))
		newInput = builder.graphView.drawables.first() as TestGraphPortView<*>
		assertEquals("Test3", newInput.model.name)
	}

    @Test
    fun shouldDuplicateUnnumberedAndNumberedInputsInEitherDrawingOrder() {
        val expected = mapOf("I" to "I3", "I2" to "I4")
        assertEquals(expected, duplicateInputs("I", "I2"))
        assertEquals(expected, duplicateInputs("I2", "I"))
    }

    @Test
    fun shouldReserveDistinctNamesWhenBareAndExplicitFirstInputsOverlap() {
        assertEquals(setOf("I2", "I3"), duplicateInputs("I", "I1").values.toSet())
    }

    private fun duplicateInputs(vararg names: String): Map<String, String> {
        val builder = GraphViewBuilder<Boolean>()
        val view = DrawingViewMockBuilder().withDrawing(builder.graphView)
        val inputs = names.map { name ->
            builder.add(TestGraphPortView.input<Boolean>(name)).also { it.model.description = Description(name) }
        }
        val contents = service.copy(inputs.map { it.id }, builder.graphView)
        val pasteInfo = service.paste(contents, view.build(), Point2D(10, 10))

        return pasteInfo.componentIds.associate { id ->
            val model = (builder.graphView.getWithId(id) as TestGraphPortView<*>).model
            model.description.value!! to model.name!!
        }
    }

	@Test
	fun shouldRenumberPastedGraphPortsInOrder() {
		val builder = GraphViewBuilder<Boolean>()
		val view = DrawingViewMockBuilder().withDrawing(builder.graphView)
		// Added out of order so that the drawing order differs from the name order.
		// The description identifies the origin of each pasted copy.
		val inputs = listOf(1, 0, 2, 3).associateWith { i ->
			builder.add(TestGraphPortView.input<Boolean>("D$i")).also { it.model.description = Description("D$i") }
		}

		val contents = service.copy(listOf(inputs[0]!!.id, inputs[1]!!.id), builder.graphView)
		val pasteInfo = service.paste(contents, view.build(), Point2D(10, 10))

		val pastedNames = pasteInfo.componentIds
			.map { (builder.graphView.getWithId(it) as TestGraphPortView<*>).model }
			.associate { it.description.value to it.name }
		assertEquals<Map<String?, String?>>(mapOf("D0" to "D4", "D1" to "D5"), pastedNames)
	}

	@Test
	fun shouldShiftPastedGroupPastItsOwnOriginalNames() {
		val builder = GraphViewBuilder<Boolean>()
		val view = DrawingViewMockBuilder().withDrawing(builder.graphView)
		val inputs = (0..2).map { i ->
			builder.add(TestGraphPortView.input<Boolean>("D$i")).also { it.model.description = Description("D$i") }
		}
		val contents = service.copy(inputs.map { it.id }, builder.graphView)
		// Only D1 remains taken, so D0, D1, D2 shift to D2, D3, D4, overlapping their own original names
		inputs[0].model.name = "A"
		inputs[2].model.name = "B"

		val pasteInfo = service.paste(contents, view.build(), Point2D(10, 10))

		val pastedNames = pasteInfo.componentIds
			.map { (builder.graphView.getWithId(it) as TestGraphPortView<*>).model }
			.associate { it.description.value to it.name }
		assertEquals<Map<String?, String?>>(mapOf("D0" to "D2", "D1" to "D3", "D2" to "D4"), pastedNames)
	}

	private fun createMetaGraph(): ContainerLibraryElement {
		val library = LibraryModule.libraryHolder.library
		val metaGraph = TestLibraryBuilder().addInnerCustomComponent(library)
		val libraryElement = library.getContainerLibraryElement(metaGraph.uuid)!!
		LibraryModule.libraryService.updateContainerLibraryElement(library, metaGraph, libraryElement)
		return libraryElement
	}
}