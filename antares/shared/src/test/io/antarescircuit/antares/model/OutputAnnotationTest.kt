package io.antarescircuit.antares.model

import kotlin.test.Test
import kotlin.test.assertEquals

class OutputAnnotationTest {

	@Test
	fun shouldRecognizePersistedAnnotationNames() {
		assertEquals(OutputAnnotation.NONE, OutputAnnotation.withName("none"))
		assertEquals(OutputAnnotation.TRI_STATE, OutputAnnotation.withName("triState"))
		assertEquals(OutputAnnotation.MASTER_SLAVE, OutputAnnotation.withName("masterSlave"))
	}
}
