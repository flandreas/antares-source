package io.antarescircuit.antares.view.register

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.register.Register
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.jabbah.graph.view.GraphProperties

@Suppress("unused") // Reflection
class RegisterViewBeanInfo : DigitalComponentViewBeanInfo<RegisterView>() {

    companion object {
        private val text = GraphProperties.label(name = "text")
        private val bitWidth = AntaresProperties.bitWidth()
        private val signalRepresentation = AntaresProperties.signalRepresentation()
        private val clockLogic = CommandPropertySwing("clockLogic", Register.CLOCK_LOGIC_KEY, Logic::class.java, componentBeanProvider)
        private val writeEnableLogic = CommandPropertySwing("writeEnableLogic", Register.WRITE_ENABLE_LOGIC_KEY, Logic::class.java, componentBeanProvider)
        private val useOutputEnable = CommandPropertySwing("useOutputEnable", Register.USE_OUTPUT_ENABLE_KEY, Boolean::class.java, componentBeanProvider)
        private val outputEnableLogic = CommandPropertySwing("outputEnableLogic", Register.OUTPUT_ENABLE_LOGIC_KEY, Logic::class.java, componentBeanProvider)
        private val clearLogic = CommandPropertySwing("clearLogic", Register.CLEAR_LOGIC_KEY, Logic::class.java, componentBeanProvider)
        private val masterSlave = CommandPropertySwing("masterSlave", Register.MASTER_SLAVE_KEY, Boolean::class.java, componentBeanProvider)
    }

    override fun addProperties(bean: RegisterView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        properties.add(text.bind(editor, beanIdProvider(bean.id), filter = { false }))
        properties.add(bitWidth.bind(editor, beanIdProvider(bean.id)))
        properties.add(signalRepresentation.bind(editor, beanIdProvider(bean.id)))
        properties.add(clockLogic.bind(editor, beanIdProvider(bean.id)))
        properties.add(writeEnableLogic.bind(editor, beanIdProvider(bean.id)))
        properties.add(useOutputEnable.bind(editor, beanIdProvider(bean.id), editable = !bean.model.outputEnable.isConnected))
        if (bean.model.useOutputEnable) {
            properties.add(outputEnableLogic.bind(editor, beanIdProvider(bean.id)))
        }
        properties.add(clearLogic.bind(editor, beanIdProvider(bean.id)))
        properties.add(masterSlave.bind(editor, beanIdProvider(bean.id)))
    }
}