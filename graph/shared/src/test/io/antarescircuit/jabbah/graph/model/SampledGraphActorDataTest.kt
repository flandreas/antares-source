package io.antarescircuit.jabbah.graph.model

import io.antarescircuit.jabbah.graph.model.port.PortImpl
import kotlin.test.Test
import kotlin.test.assertEquals

class SampledGraphActorDataTest {

	@Test
	fun shouldPreserveNullValuesAndInputOrderInDataToString() {
		val p4 = PortImpl<Any>(PortType.INPUT).apply { portId = 4 }
		val p2 = PortImpl<Any>(PortType.INPUT).apply { portId = 2 }

		val singleNull = SampledGraphActorData(p4, listOf(p4))
		assertEquals("{4=null}", singleNull.dataToString())

		val multiOrder = SampledGraphActorData(p4, listOf(p4, p2))
		assertEquals("{4=null, 2=null}", multiOrder.dataToString())
	}
}
