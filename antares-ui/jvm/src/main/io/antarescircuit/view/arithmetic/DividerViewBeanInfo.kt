package io.antarescircuit.view.arithmetic

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.model.arithmetic.Divider

@Suppress("unused") // Reflection
class DividerViewBeanInfo : DigitalComponentViewBeanInfo<DividerView>() {

    companion object {
        private val bitWidth = AntaresProperties.bitWidth()
        private fun option(name: String) = CommandPropertySwing(
            name, "${Divider.BASE_KEY}.$name", Boolean::class.java, componentBeanProvider,
        )
        private val signedOperation = option("signedOperation")
        private val useHighDividend = option("useHighDividend")
    }

    override fun addProperties(bean: DividerView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        val id = beanIdProvider(bean.id)
        val model = bean.model
        properties.add(bitWidth.bind(
            editor, id, editable = !model.isConnected, filter = { it.width <= Divider.MAX_WIDTH },
        ))
        properties.add(signedOperation.bind(editor, id))
        properties.add(useHighDividend.bind(editor, id, editable = !model.highDividend.isConnected))
    }
}
