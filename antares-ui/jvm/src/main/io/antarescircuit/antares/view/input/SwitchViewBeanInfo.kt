package io.antarescircuit.antares.view.input

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.model.EditProperties
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.jabbah.graph.container.ControlViewComponent
import io.antarescircuit.jabbah.graph.container.ControlViewComponentBeanInfo
import io.antarescircuit.jabbah.graph.view.ControlViewBeanInfo
import io.antarescircuit.jabbah.graph.view.GraphProperties
import io.antarescircuit.jabbah.graph.view.vertice.VerticeLabelPosition

@Suppress("unused")
class SwitchViewBeanInfo : AbstractAntaresInteractableVerticeBeanInfo<SwitchView>(), ControlViewBeanInfo {

    companion object {
        private fun widthProperty(prefix: String = "") = CommandPropertySwing(
            "${prefix}buttonWidth", "element.property.Switch.buttonWidth", Int::class.javaObjectType, componentBeanProvider,
        )

        private val buttonWidth = widthProperty()
        private val controlViewButtonWidth = widthProperty("${ControlViewComponentBeanInfo.aggregatePropertyName}.")

	    private val name = EditProperties.untranslatableName()
	    private val toggle = CommandPropertySwing("toggle", SwitchView.BASE_KEY_TOGGLE, Boolean::class.java, componentBeanProvider)
		private val minOnTime = CommandPropertySwing("minOnTime", SwitchView.MIN_ON_TIME, Long::class.java, componentBeanProvider)
		private val closedOnStart = CommandPropertySwing("closedOnStart", SwitchView.CLOSED_ON_START, Boolean::class.java, componentBeanProvider)
	    private val labelPosition = GraphProperties.verticalLabelPosition()
		private val controlViewLabelPosition = GraphProperties.verticalLabelPosition(name = "${ControlViewComponentBeanInfo.aggregatePropertyName}.labelPosition")
		private val illuminated = CommandPropertySwing("illuminated", "element.property.Switch.illuminated", Boolean::class.java, componentBeanProvider)
		private val illuminationColor = AntaresProperties.lightColor("illuminationColor", "element.property.Switch.illuminationColor")
    }

    override fun addProperties(bean: SwitchView, editor: Editor, properties: MutableList<Property>) {
        super.addProperties(bean, editor, properties)

	    properties.add(name.bind(editor, beanIdProvider(bean.id)))
	    properties.add(toggle.bind(editor, beanIdProvider(bean.id)))
	    properties.add(labelPosition.bind(editor, beanIdProvider(bean.id)))
        if (bean.labelPosition == VerticeLabelPosition.INTERNAL) {
            properties.add(buttonWidth.bind(editor, beanIdProvider(bean.id), optional = true))
        }

		if (!bean.toggle) {
			properties.add(minOnTime.bind(editor, beanIdProvider(bean.id)))
		}
		properties.add(closedOnStart.bind(editor, beanIdProvider(bean.id)))
		properties.add(illuminated.bind(editor, beanIdProvider(bean.id)))
		if (bean.illuminated) {
			properties.add(illuminationColor.bind(editor, beanIdProvider(bean.id)))
		}
    }

	override fun addControlViewProperties(bean: ControlViewComponent, editor: Editor, properties: MutableList<Property>) {
		properties.add(controlViewLabelPosition.bind(editor, beanIdProvider(bean.id)))
        if ((bean.controlView as? AbstractPushButtonSwitchView<*>)?.labelPosition == VerticeLabelPosition.INTERNAL) {
            properties.add(controlViewButtonWidth.bind(editor, beanIdProvider(bean.id), optional = true))
        }
	}
}
