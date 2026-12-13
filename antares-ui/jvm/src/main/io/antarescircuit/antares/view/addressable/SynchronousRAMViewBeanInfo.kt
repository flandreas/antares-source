package io.antarescircuit.antares.view.addressable

import io.antarescircuit.jabbah.edit.Editor
import com.l2fprod.common.propertysheet.Property

@Suppress("unused")
class SynchronousRAMViewBeanInfo : AbstractRAMViewBeanInfo<SynchronousRAMView>() {

    override fun addPortProperties(bean: SynchronousRAMView, editor: Editor, properties: MutableList<Property>) {
        properties.add(separateDataPorts.bind(editor, beanIdProvider(bean.id), editable = !bean.model.isConnected))
    }
}
