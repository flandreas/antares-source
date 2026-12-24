package io.antarescircuit.view.arithmetic

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.model.arithmetic.Multiplier

@Suppress("unused") // Reflection
class MultiplierViewBeanInfo : DigitalComponentViewBeanInfo<MultiplierView>() {

    companion object {
        private val bitWidth = AntaresProperties.bitWidth()
        private fun option(name: String) = CommandPropertySwing(
            name, "${Multiplier.BASE_KEY}.$name", Boolean::class.java, componentBeanProvider,
        )
        private val signedOperation = option("signedOperation")
        private val splitProduct = option("splitProduct")
        private val useCarryIn = option("useCarryIn")
    }

    override fun addProperties(bean: MultiplierView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        val id = beanIdProvider(bean.id)
        val model = bean.model
        properties.add(bitWidth.bind(
            editor, id, editable = !model.isConnected, filter = { it.width <= Multiplier.MAX_WIDTH },
        ))
        properties.add(signedOperation.bind(editor, id))
        properties.add(splitProduct.bind(editor, id, editable = !model.product.isConnected && !model.carryOut.isConnected))
        properties.add(useCarryIn.bind(editor, id, editable = !model.carryIn.isConnected))
    }
}
