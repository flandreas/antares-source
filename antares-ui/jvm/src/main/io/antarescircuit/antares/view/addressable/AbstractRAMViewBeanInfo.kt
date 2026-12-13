package io.antarescircuit.antares.view.addressable

import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.jabbah.edit.properties.FilePathProperty
import io.antarescircuit.jabbah.graph.view.GraphProperties
import com.l2fprod.common.propertysheet.Property
import javax.swing.filechooser.FileNameExtensionFilter

/** The properties shared by all RAM views; [addPortProperties] adds the ones that change the ports. */
abstract class AbstractRAMViewBeanInfo<T : AbstractRAMView<*>> : DigitalComponentViewBeanInfo<T>() {

    companion object {
        private val addressBitWidth = AntaresProperties.bitWidth("addressWidth", "element.property.addressBitWidth")
        private val dataBitWidth = AntaresProperties.bitWidth("dataWidth", "element.property.dataBitWidth")
        private val text = GraphProperties.label(name = "text")
        private val nonVolatile = GraphProperties.nonVolatile()
        private val showContents = CommandPropertySwing("showContents", "element.property.Addressable.showContents", Boolean::class.java, componentBeanProvider)
        private val contentsRowCount = CommandPropertySwing("contentRowsCount", "element.property.Addressable.rowsCount", Int::class.java, componentBeanProvider)
        private val contentsColumnsCount = CommandPropertySwing("contentColumnsCount", "element.property.Addressable.columnsCount", Int::class.java, componentBeanProvider)
        private val loadDataSource = CommandPropertySwing("loadDataSource", "element.property.RAM.loadDataSource", Boolean::class.java, componentBeanProvider)
        private val dataSource = FilePathProperty(
            "dataSource",
            "element.property.RAM.dataSource",
            fileFilter = FileNameExtensionFilter(Translations.getString("antares.memory.format.import"), "hex", "raw", "amd", "txt"),
        )

        val separateDataPorts = CommandPropertySwing("separateDataPorts", "element.property.RAM.separateDataPorts", Boolean::class.java, componentBeanProvider)
    }

    /** Adds the properties that change the ports, which are only editable while the RAM is not connected. */
    protected open fun addPortProperties(bean: T, editor: Editor, properties: MutableList<Property>) {}

    override fun addProperties(bean: T, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)

        properties.add(addressBitWidth.bind(editor, beanIdProvider(bean.id)))
        properties.add(dataBitWidth.bind(editor, beanIdProvider(bean.id)))
        addPortProperties(bean, editor, properties)
        properties.add(text.bind(editor, beanIdProvider(bean.id), filter = { false }))
        properties.add(nonVolatile.bind(editor, beanIdProvider(bean.id)))
        properties.add(loadDataSource.bind(editor, beanIdProvider(bean.id)))
        properties.add(dataSource.bind(editor, beanIdProvider(bean.id)))
        properties.add(showContents.bind(editor, beanIdProvider(bean.id)))
        if (bean.showContents) {
            properties.add(contentsRowCount.bind(editor, beanIdProvider(bean.id)))
            properties.add(contentsColumnsCount.bind(editor, beanIdProvider(bean.id)))
        }
    }
}
