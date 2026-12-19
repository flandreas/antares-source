package io.antarescircuit.jabbah.graph.view.vertice

import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.model.AbstractComponentBeanInfo
import io.antarescircuit.jabbah.edit.model.EditProperties
import io.antarescircuit.jabbah.graph.container.ControlViewComponent
import io.antarescircuit.jabbah.graph.container.ControlViewComponentBeanInfo
import io.antarescircuit.jabbah.graph.view.ControlViewBeanInfo
import io.antarescircuit.jabbah.graph.view.GraphProperties
import io.antarescircuit.jabbah.graph.view.LabeledRectangularVerticeView
import com.l2fprod.common.propertysheet.Property
import java.beans.BeanInfo

/** Base class for implementing [BeanInfo]s for subclasses of [AbstractVerticeView]s. */
open class VerticeViewBeanInfo<T : AbstractVerticeView<*>> : AbstractComponentBeanInfo<T>(), ControlViewBeanInfo {

	companion object {
		private val modelId = GraphProperties.modelId()
		private val propDelay = GraphProperties.propagationDelay()
		private val color = EditProperties.color()
		private val name = EditProperties.untranslatableName()
		private val showName = GraphProperties.showExternalLabel()
		private val description = EditProperties.description()
		private val shadow = EditProperties.shadow()
		private val controlViewShowName = GraphProperties.showExternalLabel(name = "${ControlViewComponentBeanInfo.aggregatePropertyName}.showExternalLabel")
	}

	protected open val isShowPropagationDelay: Boolean = true
	protected open var isShowColor: Boolean = true
	protected open val isShowName: Boolean = true

	override fun addProperties(bean: T, editor: Editor, properties: MutableList<Property>) {
		super.addProperties(bean, editor, properties)

		properties.add(modelId.bind(editor, beanIdProvider(bean.id), editable = false))

		// Change position after the "ID" properties
		properties.add(properties.removeAt(properties.indexOfFirst { it.name == "location" }))

		if (isShowPropagationDelay) {
			properties.add(propDelay.bind(editor, beanIdProvider(bean.id)))
		}
		properties.add(shadow.bind(editor, beanIdProvider(bean.id)))
		if (isShowColor) {
			properties.add(color.bind(editor, beanIdProvider(bean.id)))
		}
		if (isShowName && bean is LabeledRectangularVerticeView<*>) {
			properties.add(name.bind(editor, beanIdProvider(bean.id)))
            if (bean.supportsExternalLabel) {
                properties.add(showName.bind(editor, beanIdProvider(bean.id)))
            }
		}
		properties.add(description.bind(editor, beanIdProvider(bean.id)))
	}

	override fun addControlViewProperties(bean: ControlViewComponent, editor: Editor, properties: MutableList<Property>) {
        if (isShowName && (bean.controlView as? LabeledRectangularVerticeView<*>)?.supportsExternalLabel == true) {
			properties.add(controlViewShowName.bind(editor, beanIdProvider(bean.id)))
		}
	}
}
