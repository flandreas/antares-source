package io.antarescircuit.antares.view.output

import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.model.EditProperties
import com.l2fprod.common.propertysheet.Property

@Suppress("unused")
class RgbLEDViewBeanInfo : DigitalComponentViewBeanInfo<RgbLEDView>() {

	companion object {
		private val shape = AntaresProperties.ledShape()
		private val size = EditProperties.size()
		private val hasBorder = EditProperties.border()
	}

	override fun addProperties(bean: RgbLEDView, editor: Editor, properties: MutableList<Property>) {
		super.addProperties(bean, editor, properties)
		properties.add(shape.bind(editor, beanIdProvider(bean.id)))
        properties.addAnnunciatorProperties(bean, editor, beanIdProvider(bean.id))
		properties.add(size.bind(editor, beanIdProvider(bean.id)))
		properties.add(hasBorder.bind(editor, beanIdProvider(bean.id)))
	}
}