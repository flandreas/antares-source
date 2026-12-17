package io.antarescircuit.antares.model.analog

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.model.net.CombinedNet
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnalogCombinedNetConflictTest {

	@BeforeTest
	fun setup() {
		AntaresTestRule.configure()
	}

	@Test
	fun shouldNotReportConflictBetweenUndrivenAnalogPortAndDrivenPort() {
		val signalHandler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
		val undrivenPort = AnalogPort(PortType.INOUT, "undriven")
		val drivenPort = AnalogPort(PortType.OUTPUT, "driven")
		drivenPort.setOutgoingSignalBuffered(AnalogSignal.HIGH_VOLTAGE, signalHandler)

		assertTrue(undrivenPort.isOutputFullyUndefined, "Undriven AnalogPort must report isOutputFullyUndefined == true")
		assertEquals(AnalogSignal.ZERO_VOLTAGE, undrivenPort.getOutgoingSignal())

		val combinedNet = CombinedNet<AnalogSignal>()
		val undrivenAccess = undrivenPort.createAccess()
		val drivenAccess = drivenPort.createAccess()
		combinedNet.addAccess(undrivenAccess)
		combinedNet.addAccess(drivenAccess)

		assertNull(
			combinedNet.checkAllForConflict(undrivenPort, signalHandler),
			"Undriven AnalogPort with default 0 V must not conflict with a 5 V driver"
		)
		assertNull(
			combinedNet.checkAllForConflict(undrivenAccess, signalHandler),
			"Fast path with undriven AnalogPort access must not conflict with a 5 V driver"
		)
		assertNull(
			combinedNet.checkAllForConflict(drivenPort, signalHandler),
			"Driven 5 V AnalogPort must not conflict with an undriven AnalogPort"
		)
	}
}
