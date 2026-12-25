package io.antarescircuit.view.arithmetic

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.model.arithmetic.Comparator

@Suppress("unused") // Reflection
class ComparatorViewBeanInfo : DigitalComponentViewBeanInfo<ComparatorView>() {

    companion object {
        private val bitWidth = AntaresProperties.bitWidth()
        private val signedOperation = CommandPropertySwing(
            "signedOperation", "${Comparator.BASE_KEY}.signedOperation", Boolean::class.java, componentBeanProvider,
        )
    }

    override fun addProperties(bean: ComparatorView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        val id = beanIdProvider(bean.id)
        properties.add(bitWidth.bind(editor, id))
        properties.add(signedOperation.bind(editor, id))
    }
}
