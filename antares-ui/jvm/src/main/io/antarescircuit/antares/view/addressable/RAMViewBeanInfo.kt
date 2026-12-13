package io.antarescircuit.antares.view.addressable

import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import com.l2fprod.common.propertysheet.Property

@Suppress("unused")
class RAMViewBeanInfo : AbstractRAMViewBeanInfo<RAMView>() {

    companion object {
        private val clock = CommandPropertySwing("hasClock", "element.property.RAM.clock", Boolean::class.java, componentBeanProvider)
    }

    override fun addPortProperties(bean: RAMView, editor: Editor, properties: MutableList<Property>) {
        properties.add(separateDataPorts.bind(editor, beanIdProvider(bean.id), editable = !bean.model.isConnected))
        properties.add(clock.bind(editor, beanIdProvider(bean.id), editable = !bean.model.isConnected))
    }
}
