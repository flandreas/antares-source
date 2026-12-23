package io.antarescircuit.antares.view

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.model.EditProperties
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.jabbah.graph.view.vertice.VerticeViewBeanInfo
import java.beans.BeanInfo

/**
 * Base class for implementing [BeanInfo]s for [io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView]s.
 */
open class DigitalComponentViewBeanInfo<T : OrientableRectangularVerticeView<*>> : VerticeViewBeanInfo<T>() {

	companion object {
		private val orientation = EditProperties.orientation()
		private val mirrorH = CommandPropertySwing("horizontallyMirrored", "graph.property.mirrorHorizontally", Boolean::class.java, componentBeanProvider)
		private val mirrorV = CommandPropertySwing("verticallyMirrored", "graph.property.mirrorVertically", Boolean::class.java, componentBeanProvider)
	}

	override fun addProperties(bean: T, editor: Editor, properties: MutableList<Property>) {
		super.addProperties(bean, editor, properties)
		if (bean.useOrientation) {
			properties.add(orientation.bind(editor, beanIdProvider(bean.id)))
		}
		if (bean.canMirror) {
            val mirrorEditable = !bean.model.isConnected
            properties.add(mirrorH.bind(editor, beanIdProvider(bean.id), editable = mirrorEditable))
            properties.add(mirrorV.bind(editor, beanIdProvider(bean.id), editable = mirrorEditable))
		}
	}
}