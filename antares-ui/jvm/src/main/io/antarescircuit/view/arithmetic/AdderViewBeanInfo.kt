package io.antarescircuit.view.arithmetic

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor

@Suppress("unused") // Reflection
class AdderViewBeanInfo : DigitalComponentViewBeanInfo<AdderView>() {

    companion object {
        private val bitWidth = AntaresProperties.bitWidth()
    }

    override fun addProperties(bean: AdderView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        properties.add(bitWidth.bind(editor, beanIdProvider(bean.id), editable = !bean.model.dataConnected))
    }
}
