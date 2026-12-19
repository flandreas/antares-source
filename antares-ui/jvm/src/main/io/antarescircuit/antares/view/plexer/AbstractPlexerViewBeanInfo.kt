package io.antarescircuit.antares.view.plexer

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing

abstract class AbstractPlexerViewBeanInfo<T : AbstractPlexerView<*>>(
    baseKey: String,
) : DigitalComponentViewBeanInfo<T>() {

    private val bitWidth = AntaresProperties.bitWidth()
    private val selectorBitCount = CommandPropertySwing(
        "selectorBitsCount", "$baseKey.selector", PortCount::class.java, componentBeanProvider,
    )
    private val useEnablePort = CommandPropertySwing(
        "useEnablePort", "$baseKey.useEnablePort", Boolean::class.java, componentBeanProvider,
    )
    private val enableLogic = CommandPropertySwing(
        "enableLogic", "$baseKey.enableLogic", Logic::class.java, componentBeanProvider,
    )

    override fun addProperties(bean: T, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)
        properties.add(bitWidth.bind(editor, beanIdProvider(bean.id)))
        if (!bean.model.isConnected) {
            properties.add(selectorBitCount.bind(editor, beanIdProvider(bean.id), filter = { it.count in 1..6 }))
        }
        properties.add(useEnablePort.bind(editor, beanIdProvider(bean.id), editable = !bean.model.enable.isConnected))
        if (bean.model.useEnablePort) {
            properties.add(enableLogic.bind(editor, beanIdProvider(bean.id)))
        }
    }
}
