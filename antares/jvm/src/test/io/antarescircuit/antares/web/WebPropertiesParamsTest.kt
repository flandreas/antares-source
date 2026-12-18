package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.edit.model.text.description.Description
import io.antarescircuit.jabbah.graph.model.param.GraphParamDefinition
import io.antarescircuit.jabbah.graph.model.param.StringGraphParamType
import kotlin.test.Test
import kotlin.test.assertEquals

class WebPropertiesParamsTest {

	private fun param(name: String, description: String) =
		GraphParamDefinition.create(name, StringGraphParamType, "", description = Description(description))

	@Test
	fun shouldLabelParametersByTheirShortDescription() {
		assertEquals("Bit width", paramLabel(param("BW", "Bit width.")))
		assertEquals("BW", paramLabel(param("BW", "")))
		assertEquals("BW", paramLabel(param("BW", "The number of bits of the data inputs and outputs")))
	}
}
