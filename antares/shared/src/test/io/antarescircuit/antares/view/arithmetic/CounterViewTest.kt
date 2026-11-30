package io.antarescircuit.antares.view.arithmetic

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.arithmetic.Counter
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.net.DigitalNet
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.CurrentDigitalSignalNotation
import io.antarescircuit.antares.model.signal.DigitalSignalNotation
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.view.net.DigitalEdgeView
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.geom.Rotation
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.view.Connection
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class CounterViewTest {

	init {
		AntaresTestRule.configure()
	}

	private val originalNotation = CurrentDigitalSignalNotation.notation
	private val views = mutableListOf<CounterView>()

	private fun createView(model: Counter = Counter()): CounterView =
		CounterView(model = model).also { views.add(it) }

	@AfterTest
	fun tearDown() {
		views.forEach { it.dispose() }
		CurrentDigitalSignalNotation.notation = originalNotation
	}

	@Test
	fun shouldPreserveControlConnectionsWhenBitWidthChanges() {
		assertPreservesControlConnections { it.bitWidth = BitWidth.BW_8 }
	}

	@Test
	fun shouldPreserveControlConnectionsWhenChangingToSingleBranch() {
		assertPreservesControlConnections { it.branchCount = BranchCount.BC_1 }
	}

	@Test
	fun shouldPreserveControlConnectionsWhenBranchCountChanges() {
		assertPreservesControlConnections { it.branchCount = BranchCount.BC_2 }
	}

	private fun assertPreservesControlConnections(change: (CounterView) -> Unit) {
		val view = createView()
		view.rotation = Rotation.R90
		val controlPorts = listOf(
			view.model.clockInput,
			view.model.enableInput,
			view.model.enableOutput,
			view.model.upDownInput,
			view.model.loadCountInput,
			view.model.resetInput,
			view.model.carryOutOutput,
		)
		val edges = controlPorts.map { port ->
			DigitalEdgeView(net = DigitalNet().apply { connect(port) }).also {
				val point = view.getPortConnectionPoint(port)
				it.addSegmentPoint(point)
				it.addSegmentPoint(point.add(Point2D(100, 100)))
				if (port.portType == PortType.INPUT) {
					it.connectToDestination(Connection(view, port))
				} else {
					it.connectToOrigin(Connection(view, port))
				}
			}
		}
		try {
			val controlViews = controlPorts.map { view.getPortView(it)!! }
			val connectionPoints = controlPorts.map { view.getPortConnectionPoint(it) }
			val dataViews = view.getPortViews().filter { it.port !in controlPorts }

			change(view)

			controlPorts.forEachIndexed { index, port ->
				assertSame(controlViews[index], view.getPortView(port))
				assertTrue(port.isConnected)
				assertSame(port, (edges[index].origin ?: edges[index].destination)!!.port)
				assertEquals(connectionPoints[index], view.getPortConnectionPoint(port))
			}
			assertEquals(controlPorts.size + 2 * view.branchCount.count, view.portViewCount)
			assertTrue(dataViews.none { old -> view.getPortViews().any { it === old } })
			for (index in 0 until view.branchCount.count) {
				for (port in listOf(view.model.getDataInput(index), view.model.getDataOutput(index))) {
					val portView = view.getPortView(port)!!
					assertSame(view, portView.owner)
					assertEquals(view.rotation, portView.ownerRotation)
					assertEquals(view.model.dataElementBitWidth, port.bitWidth)
				}
			}
		} finally {
			edges.forEachIndexed { index, edge ->
				edge.unconnectFromOrigin(lockEndpoint = true)
				edge.unconnectFromDestination(lockEndpoint = true)
				edge.model.unconnect(controlPorts[index])
				edge.dispose()
			}
		}
	}

	@Test
	fun shouldShowCycleLengthWithCurrentNumberSystem() {
		CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
		val view = createView()
		view.signalRepresentation = DigitalSignalRepresentation.DECIMAL
		assertEquals("CTR 16₁₀", view.label.text)
		assertTrue(view.label.bounds.width <= view.width)
	}

	@Test
	fun shouldShowTenStatesForADecadeCounter() {
		CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
		val view = createView()
		view.signalRepresentation = DigitalSignalRepresentation.DECIMAL
		view.maximumValue = "9"
		assertEquals("CTR 10₁₀", view.label.text)
		assertEquals("9", view.maximumValue)
		view.maximumValue = "0"
		assertEquals("CTR 1", view.label.text)
	}

	@Test
	fun shouldUpdateTitleWhenMaximumOrBitWidthChanges() {
		CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
		val view = createView()
		view.signalRepresentation = DigitalSignalRepresentation.DECIMAL
		view.maximumValue = "12"
		assertEquals("CTR 13₁₀", view.label.text)
		view.model.maximumValue = 11UL
		assertEquals("CTR 12₁₀", view.label.text)
		view.maximumValue = "15"
		view.bitWidth = BitWidth.BW_8
		assertEquals("CTR 256₁₀", view.label.text)
	}

	@Test
	fun shouldUpdateTitleWhenRepresentationOrNotationChanges() {
		CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
		val view = createView(Counter(BitWidth.BW_8, BranchCount.BC_2))
		view.signalRepresentation = DigitalSignalRepresentation.HEXADECIMAL
		assertEquals("CTR 100₁₆", view.label.text)
		CurrentDigitalSignalNotation.notation = DigitalSignalNotation.PREFIX
		assertEquals("CTR 0x100", view.label.text)
		view.signalRepresentation = DigitalSignalRepresentation.OCTAL
		assertEquals("CTR 0o400", view.label.text)
	}

	@Test
	fun shouldOmitCycleLengthThatDoesNotFitAndRestoreItWhenShortened() {
		CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
		val view = createView(Counter(BitWidth.of(64), BranchCount.BC_2))
		view.signalRepresentation = DigitalSignalRepresentation.DECIMAL
		assertEquals("CTR", view.label.text)
		view.maximumValue = "15"
		assertEquals("CTR 16₁₀", view.label.text)
		view.maximumValue = (ULong.MAX_VALUE - 1UL).toString()
		assertEquals("CTR", view.label.text)
		view.maximumValue = ULong.MAX_VALUE.toString()
		assertEquals("CTR", view.label.text)
	}

	@Test
	fun shouldUpdateTitleWhenModelIsExchanged() {
		CurrentDigitalSignalNotation.notation = DigitalSignalNotation.BASE_SUBSCRIPT
		val view = createView()
		view.signalRepresentation = DigitalSignalRepresentation.DECIMAL
		view.model = Counter(BitWidth.BW_8, BranchCount.BC_2)
		assertEquals("CTR 256₁₀", view.label.text)
	}

	@Test
	fun shouldEditAllControlLogicProperties() {
		val view = createView()
		view.enableInputLogic = Logic.POSITIVE
		view.enableOutputLogic = Logic.POSITIVE
		view.clockLogic = Logic.NEGATIVE
		view.loadCountLogic = Logic.NEGATIVE
		view.upDownLogic = Logic.NEGATIVE
		assertEquals(Logic.POSITIVE, view.model.enableInput.logic)
		assertEquals(Logic.POSITIVE, view.model.enableOutput.logic)
		assertEquals(Logic.NEGATIVE, view.model.clockInput.logic)
		assertEquals(Logic.NEGATIVE, view.model.loadCountInput.logic)
		assertEquals(Logic.NEGATIVE, view.model.upDownInput.logic)
	}

	@Test
	fun shouldEditUnsigned64BitMaximum() {
		val view = createView(Counter(BitWidth.of(64), BranchCount.BC_2))
		view.maximumValue = "18446744073709551614"
		assertEquals(ULong.MAX_VALUE - 1UL, view.model.maximumValue)
		assertEquals("18446744073709551614", view.maximumValue)
	}

	@Test
	fun shouldRejectInvalidMaximum() {
		val view = createView()
		assertFailsWith<IllegalArgumentException> { view.maximumValue = "16" }
		assertFailsWith<IllegalArgumentException> { view.maximumValue = "-1" }
		assertEquals("15", view.maximumValue)
	}
}
