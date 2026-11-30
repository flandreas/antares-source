package io.antarescircuit.antares.view.arithmetic

import com.l2fprod.common.propertysheet.Property
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.arithmetic.Counter
import io.antarescircuit.antares.model.net.BranchCount
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.view.AntaresProperties
import io.antarescircuit.antares.view.DigitalComponentViewBeanInfo
import io.antarescircuit.jabbah.edit.Editor
import io.antarescircuit.jabbah.edit.componentBeanProvider
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing

@Suppress("unused") // Reflection
class CounterViewBeanInfo : DigitalComponentViewBeanInfo<CounterView>() {

	companion object {
		private val bitWidth = AntaresProperties.bitWidth()
		private val branchCount = CommandPropertySwing("branchCount", "element.property.branchCount", BranchCount::class.java, componentBeanProvider)
		private val maximumValue = CommandPropertySwing("maximumValue", Counter.MAXIMUM_VALUE_BASE_KEY, String::class.java, componentBeanProvider)
		private val signalRep = AntaresProperties.signalRepresentation()
		private val loadCountLogic = CommandPropertySwing("loadCountLogic", Counter.LOAD_COUNT_BASE_KEY, Logic::class.java, componentBeanProvider)
		private val upDownLogic = CommandPropertySwing("upDownLogic", Counter.UP_DOWN_BASE_KEY, Logic::class.java, componentBeanProvider)
		private val enableInputLogic = CommandPropertySwing("enableInputLogic", Counter.ENABLE_INPUT_BASE_KEY, Logic::class.java, componentBeanProvider)
		private val enableOutputLogic = CommandPropertySwing("enableOutputLogic", Counter.ENABLE_OUTPUT_BASE_KEY, Logic::class.java, componentBeanProvider)
		private val clockLogic = CommandPropertySwing("clockLogic", Counter.CLOCK_BASE_KEY, Logic::class.java, componentBeanProvider)
		private val masterSlave = CommandPropertySwing("masterSlave", Counter.MASTER_SLAVE_BASE_KEY, Boolean::class.java, componentBeanProvider)
	}

	override fun addProperties(bean: CounterView, editor: Editor, properties: MutableList<Property>) {
		super.addProperties(bean, editor, properties)

		val dataConnected = (0 until bean.branchCount.count).any {
			bean.model.getDataInput(it).isConnected || bean.model.getDataOutput(it).isConnected
		}

		properties.add(bitWidth.bind(editor, beanIdProvider(bean.id), editable = !dataConnected))
		properties.add(branchCount.bind(editor, beanIdProvider(bean.id), editable = !dataConnected, filter = { bean.model.supportedBranchCounts.contains(it)} ))
		properties.add(signalRep.bind(editor, beanIdProvider(bean.id), filter = { it != DigitalSignalRepresentation.FIXED_POINT && it != DigitalSignalRepresentation.BINARY }))
		properties.add(maximumValue.bind(editor, beanIdProvider(bean.id)))
		properties.add(loadCountLogic.bind(editor, beanIdProvider(bean.id)))
		properties.add(upDownLogic.bind(editor, beanIdProvider(bean.id)))
		properties.add(enableInputLogic.bind(editor, beanIdProvider(bean.id)))
		properties.add(enableOutputLogic.bind(editor, beanIdProvider(bean.id)))
		properties.add(clockLogic.bind(editor, beanIdProvider(bean.id)))
		properties.add(masterSlave.bind(editor, beanIdProvider(bean.id)))
	}
}
