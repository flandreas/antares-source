package io.antarescircuit.antares.view.output

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.jabbah.io.StorableCloner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LEDViewTest {
    init {
        AntaresTestRule.configure()
    }

    private val view = LEDView(ledShape = LEDShape.AnnunciatorLight)

    @Test
    fun shouldFitTheNameAndKeepTheInputFixed() {
        val width = view.width
        val x = view.x
        view.name = "Hydraulic pressure warning"
        assertTrue(view.width > width)
        assertEquals(0.0, view.width % width)
        assertEquals(x, view.x)
        assertEquals(view.bounds.center, view.label.location)
        assertEquals(view.name, view.label.text)
        val expanded = view.width
        view.secretUntilLit = true
        assertEquals(expanded, view.width)
        view.name = "A"
        assertEquals(width, view.width)
        view.showExternalLabel = false
        view.ledShape = LEDShape.Circle
        assertFalse(view.showExternalLabel)
        assertEquals(width, view.width)
    }

    @Test
    fun shouldKeepTheConfiguredWidthUntilCleared() {
        val originalX = view.x
        view.name = "Hydraulic pressure warning"
        val automatic = view.width
        view.annunciatorWidth = 37
        assertEquals(37.0, view.width)
        assertEquals(view.bounds.center, view.label.location)
        assertEquals(view.name, view.label.text)
        view.name = "A"
        assertEquals(37.0, view.width)
        assertEquals(view.bounds.center, view.label.location)
        assertEquals(originalX, view.x)
        view.ledShape = LEDShape.Square
        assertEquals(view.height, view.width)
        view.ledShape = LEDShape.AnnunciatorLight
        assertEquals(37.0, view.width)
        view.name = "Hydraulic pressure warning"
        view.annunciatorWidth = 0
        assertNull(view.annunciatorWidth)
        assertEquals(automatic, view.width)
    }

    @Test
    fun shouldSwapLitColorsAndDimOrHideUnlitText() {
        val light = view.lightColor
        for (mode in LEDIllumination.entries) {
            view.illumination = mode
            view.model.isOn = false
            view.secretUntilLit = false
            val unlit = view.annunciatorColors()
            assertEquals(light.offColor, unlit.background)
            assertEquals(light.offColor.between(light.onColor, 0.20f), unlit.text)
            view.secretUntilLit = true
            assertNull(view.annunciatorColors().text)
            view.model.isOn = true
            val lit = view.annunciatorColors()
            val background = mode == LEDIllumination.Background
            assertEquals(light.executeColor(background), lit.background)
            assertEquals(light.executeColor(!background), lit.text)
        }
    }

    @Test
    fun shouldPreserveAnnunciatorSettingsInStorageAndControls() {
        view.annunciatorWidth = 81
        view.illumination = LEDIllumination.Text
        view.secretUntilLit = true
        for (copy in listOf(StorableCloner.clone(view), view.createControlView() as LEDView)) {
            assertEquals(LEDShape.AnnunciatorLight, copy.ledShape)
            assertEquals(81.0, copy.width)
            assertEquals(LEDIllumination.Text, copy.illumination)
            assertTrue(copy.secretUntilLit)
        }
    }
}
