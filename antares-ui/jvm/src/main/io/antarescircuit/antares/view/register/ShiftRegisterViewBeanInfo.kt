package io.antarescircuit.antares.view.register

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.register.ShiftRegister
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing

@Suppress("unused")
class ShiftRegisterViewBeanInfo : DigitalComponentViewBeanInfo<ShiftRegisterView>() {
    companion object {
        private fun <T> property(name: String, type: Class<T>) =
            CommandPropertySwing(name, "${ShiftRegister.BASE_KEY}.$name", type, componentBeanProvider)

        private val numberOfStages = property("numberOfStages", Int::class.java)
        private val shiftDirection = property("shiftDirection", Boolean::class.java)
        private val parallelLoad = property("parallelLoad", Boolean::class.java)
        private val parallelOutput = property("parallelOutput", Boolean::class.java)
        private val combineDataBits = property("combineDataBits", Boolean::class.java)
        private val enableLogic = property("enableLogic", Logic::class.java)
        private val resetLogic = property("resetLogic", Logic::class.java)
        private val shiftLoadLogic = property("shiftLoadLogic", Logic::class.java)
        private val clockLogic = property("clockLogic", Logic::class.java)
    }

    override fun addProperties(bean: ShiftRegisterView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        val ids = beanIdProvider(bean.id)
        val model = bean.model
        val dataPorts = 0 until model.dataPortCount
        val inputsConnected = bean.parallelLoad && dataPorts.any { model.getDataInput(it).isConnected }
        val outputsConnected = bean.parallelOutput && dataPorts.any { model.getDataOutput(it).isConnected }
        val dataConnected = inputsConnected || outputsConnected
        val resize = !dataConnected && !model.serialRight.isConnected
        properties.add(numberOfStages.bind(editor, ids, editable = resize))
        properties.add(shiftDirection.bind(editor, ids, editable = !model.directionInput.isConnected))
        properties.add(parallelLoad.bind(editor, ids, editable = !inputsConnected && !model.shiftLoadInput.isConnected))
        properties.add(parallelOutput.bind(editor, ids, editable = !outputsConnected))
        properties.add(combineDataBits.bind(editor, ids, editable = resize))
        properties.add(enableLogic.bind(editor, ids))
        properties.add(resetLogic.bind(editor, ids))
        if (bean.parallelLoad) properties.add(shiftLoadLogic.bind(editor, ids))
        properties.add(clockLogic.bind(editor, ids))
    }
}
