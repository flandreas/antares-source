package io.antarescircuit.antares.view.flipflop

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.flipflop.AbstractFlipFlop
import io.antarescircuit.antares.model.flipflop.DFlipFlop
import io.antarescircuit.antares.model.flipflop.JKFlipFlop
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import io.antarescircuit.antares.model.flipflop.TFlipFlop
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing

abstract class AbstractFlipFlopViewBeanInfo<T: AbstractFlipFlopView<*>>(
    private val triggerOptional: Boolean = false
) : DigitalComponentViewBeanInfo<T>() {

    companion object {
        private val trigger = CommandPropertySwing("trigger", AbstractFlipFlop.TRIGGER_BASE_KEY, Trigger::class.java, componentBeanProvider)
        private val triggerLogic = CommandPropertySwing("triggerLogic", AbstractFlipFlop.TRIGGER_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
        private val usePresetClear = CommandPropertySwing("usePresetClear", AbstractFlipFlop.USE_PRESET_CLEAR_BASE_KEY, Boolean::class.java, componentBeanProvider)
        private val presetLogic = CommandPropertySwing("presetLogic", AbstractFlipFlop.PRESET_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
        private val clearLogic = CommandPropertySwing("clearLogic", AbstractFlipFlop.CLEAR_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
        private val masterSlave = CommandPropertySwing("masterSlave", AbstractFlipFlop.MASTER_SLAVE_BASE_KEY, Boolean::class.java, componentBeanProvider)
    }

    override fun addProperties(bean: T, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        if (bean.model.supportTriggerSelection) {
            // Setting trigger to null hides the clock and preset/clear ports. Only allow if unconnected.
            properties.add(trigger.bind(
                editor,
                beanIdProvider(bean.id),
                editable = bean.model.arePresetAndClearUnconnected && !bean.model.triggerInput.isConnected,
                optional = triggerOptional,
            ))
        }
        if (bean.model.trigger != null) {
            properties.add(triggerLogic.bind(editor, beanIdProvider(bean.id)))
        }
        if (bean.model.arePresetAndClearUnconnected) {
            properties.add(usePresetClear.bind(editor, beanIdProvider(bean.id), editable = bean.model.trigger != null))
        }
        if (bean.model.usePresetClear) {
            properties.add(presetLogic.bind(editor, beanIdProvider(bean.id)))
            properties.add(clearLogic.bind(editor, beanIdProvider(bean.id)))
        }
        if (bean.model.trigger == Trigger.EDGE) {
            properties.add(masterSlave.bind(editor, beanIdProvider(bean.id)))
        }
    }
}

@Suppress("unused") // Reflection
class SRFlipFlopViewBeanInfo : AbstractFlipFlopViewBeanInfo<SRFlipFlopView>(triggerOptional = true) {

    companion object {
        private val setLogic = CommandPropertySwing("setLogic", SRFlipFlop.SET_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
        private val resetLogic = CommandPropertySwing("resetLogic", SRFlipFlop.RESET_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
    }

    override fun addProperties(bean: SRFlipFlopView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        properties.add(setLogic.bind(editor, beanIdProvider(bean.id)))
        properties.add(resetLogic.bind(editor, beanIdProvider(bean.id)))
    }
}

@Suppress("unused") // Reflection
class DFlipFlopViewBeanInfo : AbstractFlipFlopViewBeanInfo<DFlipFlopView>(triggerOptional = false) {

    companion object {
        private val dLogic = CommandPropertySwing("dataLogic", DFlipFlop.DATA_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
    }

    override fun addProperties(bean: DFlipFlopView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        properties.add(dLogic.bind(editor, beanIdProvider(bean.id)))
    }
}

@Suppress("unused") // Reflection
class JKFlipFlopViewBeanInfo : AbstractFlipFlopViewBeanInfo<JKFlipFlopView>(triggerOptional = false) {

    companion object {
        // JavaBeans preserves the initial capitals in getJLogic/getKLogic.
        private val jLogic = CommandPropertySwing("JLogic", JKFlipFlop.J_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
        private val kLogic = CommandPropertySwing("KLogic", JKFlipFlop.K_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
    }

    override fun addProperties(bean: JKFlipFlopView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        properties.add(jLogic.bind(editor, beanIdProvider(bean.id)))
        properties.add(kLogic.bind(editor, beanIdProvider(bean.id)))
    }
}

@Suppress("unused") // Reflection
class TFlipFlopViewBeanInfo : AbstractFlipFlopViewBeanInfo<TFlipFlopView>(triggerOptional = false) {

    companion object {
        // JavaBeans preserves the initial capitals in getTLogic/getTLogic.
        private val tLogic = CommandPropertySwing("TLogic", TFlipFlop.T_LOGIC_BASE_KEY, Logic::class.java, componentBeanProvider)
    }

    override fun addProperties(bean: TFlipFlopView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        properties.add(tLogic.bind(editor, beanIdProvider(bean.id)))
    }
}
