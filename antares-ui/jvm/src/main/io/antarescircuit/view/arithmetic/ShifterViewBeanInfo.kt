package io.antarescircuit.view.arithmetic

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.model.arithmetic.ShiftDirection
import io.antarescircuit.model.arithmetic.ShiftMode
import io.antarescircuit.model.arithmetic.Shifter

@Suppress("unused") // Reflection
class ShifterViewBeanInfo : DigitalComponentViewBeanInfo<ShifterView>() {

    companion object {
        private val bitWidth = AntaresProperties.bitWidth()
        private fun <T : Any> option(name: String, type: Class<T>) = CommandPropertySwing(
            name, "${Shifter.BASE_KEY}.$name", type, componentBeanProvider,
        )
        private val dynamic = option("dynamicShiftDirection", Boolean::class.java)
        private val direction = option("shiftDirection", ShiftDirection::class.java)
        private val mode = option("mode", ShiftMode::class.java)
    }

    override fun addProperties(bean: ShifterView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        val id = beanIdProvider(bean.id)
        val model = bean.model
        properties.add(bitWidth.bind(editor, id, editable = !model.isConnected))
        properties.add(dynamic.bind(editor, id, editable = !model.directionInput.isConnected))
        if (!model.dynamicShiftDirection) properties.add(direction.bind(editor, id))
        properties.add(mode.bind(editor, id))
    }
}
