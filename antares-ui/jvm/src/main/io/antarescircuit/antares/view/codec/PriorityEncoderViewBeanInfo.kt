package io.antarescircuit.antares.view.codec

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.codec.PriorityEncoder
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing

@Suppress("unused") // Reflection
class PriorityEncoderViewBeanInfo : DigitalComponentViewBeanInfo<PriorityEncoderView>() {

    private val inputs = CommandPropertySwing(
        "inputBitsCount", "${PriorityEncoder.BASE_KEY}.inputs", PortCount::class.java, componentBeanProvider,
    )
    private val combine = CommandPropertySwing(
        "combineInputBits", "${PriorityEncoder.BASE_KEY}.combineInputBits", Boolean::class.java, componentBeanProvider,
    )
    private val useEnable = CommandPropertySwing(
        "useEnablePort", "${PriorityEncoder.BASE_KEY}.useEnablePort", Boolean::class.java, componentBeanProvider,
    )
    private val direction = CommandPropertySwing(
        "enableDirection", "${PriorityEncoder.BASE_KEY}.enableDirection", Direction::class.java, componentBeanProvider,
    )
    private val logic = CommandPropertySwing(
        "enableLogic", "${PriorityEncoder.BASE_KEY}.enableLogic", Logic::class.java, componentBeanProvider,
    )

    override fun addProperties(bean: PriorityEncoderView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        val id = beanIdProvider(bean.id)
        val canChangeInputs = !bean.model.isConnected
        properties.add(inputs.bind(editor, id, editable = canChangeInputs, filter = { it.count in PriorityEncoder.INPUT_BITS }))
        properties.add(combine.bind(editor, id, editable = canChangeInputs))
        properties.add(useEnable.bind(editor, id, editable = !bean.model.enable.isConnected))
        if (bean.useEnablePort) {
            properties.add(direction.bind(editor, id, filter = { it in Direction.VERTICAL }))
            properties.add(logic.bind(editor, id))
        }
    }
}
