package io.antarescircuit.antares.view.codec

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.codec.Decoder
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing

@Suppress("unused") // Reflection
class DecoderViewBeanInfo : DigitalComponentViewBeanInfo<DecoderView>() {

    private val selector = CommandPropertySwing(
        "selectorBitsCount", "${Decoder.BASE_KEY}.selector", PortCount::class.java, componentBeanProvider,
    )
    private val combine = CommandPropertySwing(
        "combineSelectBits", "${Decoder.BASE_KEY}.combineSelectBits", Boolean::class.java, componentBeanProvider,
    )
    private val useEnable = CommandPropertySwing(
        "useEnablePort", "${Decoder.BASE_KEY}.useEnablePort", Boolean::class.java, componentBeanProvider,
    )
    private val direction = CommandPropertySwing(
        "enableDirection", "${Decoder.BASE_KEY}.enableDirection", Direction::class.java, componentBeanProvider,
    )
    private val logic = CommandPropertySwing(
        "enableLogic", "${Decoder.BASE_KEY}.enableLogic", Logic::class.java, componentBeanProvider,
    )
    private val triState = CommandPropertySwing(
        "triStateOutputs", "${Decoder.BASE_KEY}.triStateOutputs", Boolean::class.java, componentBeanProvider,
    )

    override fun addProperties(bean: DecoderView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        val id = beanIdProvider(bean.id)
        val canChangeSelectPins = !bean.model.isConnected
        properties.add(selector.bind(editor, id, editable = canChangeSelectPins, filter = { it.count in Decoder.SELECT_BITS }))
        properties.add(combine.bind(editor, id, editable = canChangeSelectPins))
        properties.add(useEnable.bind(editor, id, editable = !bean.model.enable.isConnected))
        if (bean.useEnablePort) {
            properties.add(direction.bind(editor, id, filter = { it in Direction.VERTICAL }))
            properties.add(logic.bind(editor, id))
            properties.add(triState.bind(editor, id))
        }
    }
}
