package io.antarescircuit.view.arithmetic

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor

@Suppress("unused") // Reflection
class SubtractorViewBeanInfo : DigitalComponentViewBeanInfo<SubtractorView>() {

    companion object {
        private val bitWidth = AntaresProperties.bitWidth()
    }

    override fun addProperties(bean: SubtractorView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        properties.add(bitWidth.bind(editor, beanIdProvider(bean.id), editable = !bean.model.dataConnected))
    }
}
