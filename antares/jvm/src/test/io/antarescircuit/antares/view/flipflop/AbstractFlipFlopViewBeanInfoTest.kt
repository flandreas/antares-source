package io.antarescircuit.antares.view.flipflop

import com.l2fprod.common.propertysheet.Property
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.antarescircuit.antares.AntaresJvmTestRule
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.net.DigitalNet
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Drawing
import io.antarescircuit.jabbah.edit.DrawingViewMockBuilder
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.properties.AbstractReflectionPropertySwing
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * This test covers logic in [AbstractFlipFlopViewBeanInfo] (SUT), but uses [SRFlipFlopViewBeanInfo]
 * as concrete class.
 */
class AbstractFlipFlopViewBeanInfoTest {

    private val editor = mock<Editor>()
    private val beanInfo: AbstractFlipFlopViewBeanInfo<SRFlipFlopView> = SRFlipFlopViewBeanInfo()
    private val view: SRFlipFlopView
    private val drawingView = DrawingViewMockBuilder().build<Component, Drawing<Component>>()

    init {
        AntaresJvmTestRule.configure()
        view = SRFlipFlopView()
        every { editor.view } returns drawingView
    }

    @AfterTest
    fun tearDown() {
        view.dispose()
    }

    @Test
    fun shouldAllowChangingTriggerAndPresetClearWhenUnconnected() {
        for (trigger in Trigger.entries) {
            view.trigger = trigger
            val properties = properties()

            assertTrue(properties.getValue("trigger").isEditable, "$trigger trigger")
            assertTrue(properties.getValue("usePresetClear").isEditable, "$trigger usePresetClear")
        }
    }

    @Test
    fun shouldProtectConnectedPortsFromBeingHidden() {
        for (trigger in Trigger.entries) {
            view.trigger = trigger
            for (usePresetClear in listOf(false, true)) {
                view.usePresetClear = usePresetClear
                for (port in view.model.getPorts().filterIsInstance<DigitalPort>()) {
                    val net = DigitalNet()
                    net.connect(port)
                    try {
                        val properties = properties()
                        val context = "$trigger, usePresetClear=$usePresetClear, port=${port.name}"

                        assertFalse(properties.getValue("horizontallyMirrored").isEditable, context)
                        assertFalse(properties.getValue("verticallyMirrored").isEditable, context)
                        val presetClearConnected = port == view.model.presetInput || port == view.model.clearInput
                        // A null trigger hides the clock and preset/clear ports, but leaves data/output ports visible.
                        val triggerEditable = !presetClearConnected && port != view.model.triggerInput
                        assertEquals(triggerEditable, properties.getValue("trigger").isEditable, context)
                        assertEquals(!presetClearConnected, properties.containsKey("usePresetClear"), context)
                        if (!presetClearConnected) {
                            assertTrue(properties.getValue("usePresetClear").isEditable, context)
                        }
                        assertTrue(properties.getValue("triggerLogic").isEditable, context)
                    } finally {
                        net.unconnect(port)
                    }

                    val properties = properties()
                    assertTrue(properties.getValue("horizontallyMirrored").isEditable, port.name)
                    assertTrue(properties.getValue("verticallyMirrored").isEditable, port.name)
                    assertTrue(properties.getValue("trigger").isEditable, port.name)
                    assertTrue(properties.getValue("usePresetClear").isEditable, port.name)
                }
            }
        }
    }

    @Test
    fun shouldDisablePresetClearWithoutTrigger() {
        view.trigger = null
        val properties = properties()
        val usePresetClear = properties.getValue("usePresetClear")
        usePresetClear.readFromObject(view)

        assertFalse(usePresetClear.isEditable)
        assertEquals(false, usePresetClear.value)
        assertTrue(properties.getValue("trigger").isEditable)
        assertFalse(properties.containsKey("presetLogic"))
        assertFalse(properties.containsKey("clearLogic"))
    }

    @Test
    fun shouldShowPresetAndClearLogicOnlyWhenPresetClearIsEnabled() {
        for (enabled in listOf(false, true, false)) {
            view.usePresetClear = enabled
            val properties = properties()

            assertEquals(enabled, properties.containsKey("presetLogic"))
            assertEquals(enabled, properties.containsKey("clearLogic"))
        }
    }

    @Test
    fun shouldAllowEditingPresetAndClearLogicWhileConnected() {
        view.usePresetClear = true
        for (port in listOf(view.model.presetInput, view.model.clearInput)) {
            val net = DigitalNet()
            net.connect(port)
            try {
                val properties = properties()

                assertTrue(properties.getValue("presetLogic").isEditable, port.name)
                assertTrue(properties.getValue("clearLogic").isEditable, port.name)
            } finally {
                net.unconnect(port)
            }
        }
    }

    @Test
    fun shouldShowTriggerLogicAndMasterSlaveAccordingToTrigger() {
        for (trigger in listOf(null, Trigger.LEVEL, Trigger.EDGE, null)) {
            view.trigger = trigger
            val properties = properties()

            assertEquals(trigger != null, properties.containsKey("triggerLogic"), "$trigger triggerLogic")
            assertEquals(trigger == Trigger.EDGE, properties.containsKey("masterSlave"), "$trigger masterSlave")
            if (trigger == Trigger.EDGE) {
                assertTrue(properties.getValue("masterSlave").isEditable)
            }
        }
    }

    @Test
    fun shouldRefreshDependentPropertiesAfterRemovingTrigger() {
        view.usePresetClear = true
        view.masterSlave = true
        assertTrue(properties().getValue("usePresetClear").isEditable)
        assertTrue(properties().containsKey("presetLogic"))
        assertTrue(properties().containsKey("clearLogic"))
        assertTrue(properties().containsKey("masterSlave"))

        view.trigger = null
        val properties = properties()

        assertFalse(view.usePresetClear)
        assertFalse(view.masterSlave)
        assertFalse(view.getPortView(view.model.triggerInput)!!.visible)
        assertFalse(view.getPortView(view.model.presetInput)!!.visible)
        assertFalse(view.getPortView(view.model.clearInput)!!.visible)
        assertFalse(properties.getValue("usePresetClear").isEditable)
        for (name in listOf("triggerLogic", "presetLogic", "clearLogic", "masterSlave")) {
            assertFalse(properties.containsKey(name), name)
        }
    }

    @Test
    fun shouldMakeTriggerOptionalOnlyWhenRequestedByBeanInfo() {
        val optionalTrigger = properties().getValue("trigger") as AbstractReflectionPropertySwing<*>
        assertTrue(optionalTrigger.optional)

        val dFlipFlopView = DFlipFlopView()
        try {
            val requiredTrigger = DFlipFlopViewBeanInfo().getProperties(dFlipFlopView, editor)
                .single { it.name == "trigger" } as AbstractReflectionPropertySwing<*>
            assertFalse(requiredTrigger.optional)
        } finally {
            dFlipFlopView.dispose()
        }
    }

    @Test
    fun shouldDisableFlipFlopPropertiesWhenDrawingIsReadOnly() {
        view.usePresetClear = true
        every { drawingView.editable } returns false
        val properties = properties()

        for (name in listOf("trigger", "triggerLogic", "usePresetClear", "presetLogic", "clearLogic", "masterSlave")) {
            assertFalse(properties.getValue(name).isEditable, name)
        }
    }

    private fun properties(): Map<String, Property> =
        beanInfo.getProperties(view, editor).associateBy { it.name }
}
