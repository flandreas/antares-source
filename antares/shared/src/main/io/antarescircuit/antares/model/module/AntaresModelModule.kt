package io.antarescircuit.antares.model.module

import io.antarescircuit.antares.dsl.AntaresDslModule
import io.antarescircuit.antares.model.AntaresGraphTypes
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.addressable.*
import io.antarescircuit.antares.model.analog.*
import io.antarescircuit.antares.model.analysis.CircuitAnalysisService
import io.antarescircuit.antares.model.arithmetic.BitExtender
import io.antarescircuit.antares.model.arithmetic.Counter
import io.antarescircuit.antares.model.arithmetic.Random
import io.antarescircuit.antares.model.expression.BooleanExpressionLibraryItem
import io.antarescircuit.antares.model.expression.BooleanExpressionNotation
import io.antarescircuit.antares.model.expression.BooleanExpressionService
import io.antarescircuit.antares.model.expression.BooleanExpressionStorable
import io.antarescircuit.antares.model.flipflop.DFlipFlop
import io.antarescircuit.antares.model.flipflop.JKFlipFlop
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import io.antarescircuit.antares.model.flipflop.TFlipFlop
import io.antarescircuit.antares.model.fsm.*
import io.antarescircuit.antares.model.gate.*
import io.antarescircuit.antares.model.gate.NonUnaryLogicGateType.*
import io.antarescircuit.antares.model.gate.UnaryLogicGateType.Buffer
import io.antarescircuit.antares.model.gate.UnaryLogicGateType.Not
import io.antarescircuit.antares.model.inout.DigitalCircuitInOutImpl
import io.antarescircuit.antares.model.input.*
import io.antarescircuit.antares.model.net.*
import io.antarescircuit.antares.model.output.*
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.port.SubCircuitPort
import io.antarescircuit.antares.model.signal.BitWidthGraphParamType
import io.antarescircuit.antares.model.signal.DigitalSignalColor
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.model.signal.FixedPointConfig
import io.antarescircuit.antares.model.testcase.CombinedTestcaseRunner
import io.antarescircuit.antares.model.testcase.Testcase
import io.antarescircuit.antares.model.testcase.TestcaseAppService
import io.antarescircuit.antares.model.testcase.Testcases
import io.antarescircuit.antares.model.truthtable.*
import io.antarescircuit.antares.model.vertice.AntaresSubGraphVerticeRefActivationRecord
import io.antarescircuit.antares.view.analog.engine.AnalogCircuitAnalysis
import io.antarescircuit.antares.view.output.LightColorGraphParamType
import io.antarescircuit.antares.view.port.AntaresPortFactory
import io.antarescircuit.jabbah.base.AbstractModule
import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.model.GraphFactory
import io.antarescircuit.jabbah.graph.model.GraphType
import io.antarescircuit.jabbah.graph.model.module.GraphModelModule
import io.antarescircuit.jabbah.graph.model.param.GraphParamTypeRegistry
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVerticeRef
import io.antarescircuit.jabbah.graph.view.usecase.UsecaseRecorder
import io.antarescircuit.jabbah.io.IOModule
import io.antarescircuit.jabbah.io.TypeMap

/**
 * Module definitions for the [io.antarescircuit.antares.model] module.
 */
object AntaresModelModule : AbstractModule() {

	val truthTableService = TruthTableService()
	val booleanExpressionService = BooleanExpressionService()
	val circuitAnalysisService = CircuitAnalysisService()
	val testcaseAppService = TestcaseAppService()
	val fsmEditorService: FSMEditorService = FSMEditorServiceImpl()
	val fsmTransitionService: FSMTransitionService = FSMTransitionServiceImpl()

	override fun initialize() {
		customizeProperties(BaseModule.properties)
		configureTypeMap(IOModule.typeMap)

		registerGraphTypes()
		registerGraphParamTypes()

		AntaresDslModule.require()

		GraphModelModule.portFactory = AntaresPortFactory()
		GraphModelModule.graphFactory = object : GraphFactory {
			override fun create(name: TranslatableText, type: GraphType): Graph =
				when (type) {
					AntaresGraphTypes.Digital -> DigitalGraph(name)
					AntaresGraphTypes.Analog -> AnalogGraph(name)
					else -> throw IllegalArgumentException("Unsupported GraphType $type")
				}
		}

		GraphModelModule.subGraphVerticeRefActivationRecordFactory = { verticeRef: SubGraphVerticeRef, signalHandler: SignalHandler ->
			AntaresSubGraphVerticeRefActivationRecord(verticeRef, signalHandler)
		}
	}

	override fun resetDependencies() {
		AntaresDslModule.reset()
	}

	private fun customizeProperties(properties: Properties) {
		properties.set(CurrentDefaultPropagationDelay.PROP_DEFAULT_PROPAGATION_DELAY, 20)
		properties.set(CurrentSwitchPropagationDelay.PROP_DEFAULT_DELAY, 1_000)
		properties.set(UsecaseRecorder.PROP_DEF_DELAY_MS, properties.getInt(CurrentSwitchPropagationDelay.PROP_DEFAULT_DELAY) / 1_000)
		properties.set(DigitalSignalColor.PROP_DIFFERENT_NON_ZERO_MULTI_BIT_COLOR, true)

		properties.set(UndefinedGateInputBehavior.PROP_UNDEFINED_GATE_INPUT_BEHAVIOR, UndefinedGateInputBehavior.ReadAs0.customName)
		properties.set(TruthTableService.PROP_TRUTH_TABLE_MAX_INPUTS, 8)
		properties.set(TruthTableService.PROP_TRUTH_TABLE_MAX_OUTPUTS, 8)
		properties.set(BooleanExpressionNotation.PROP_NOTATION, BooleanExpressionNotation.ARITHMETIC.customName)
		properties.set(BooleanExpressionNotation.PROP_OMIT_AND, true)
		properties.set(BooleanExpressionNotation.PROP_AND_PARENTHESIS, false)

		properties.set(AnalogCircuitAnalysis.PROP_TIME_STEP, AnalogCircuitAnalysis.DEF_TIME_STEP)
		properties.set(CombinedTestcaseRunner.PROP_CHECK_PROP_DELAY_CONSISTENCY, true)
		properties.set(DigitalPort.PROP_ADJUST_BIT_WIDTH, true)

		properties.set(DigitalSignalRepresentation.PROP_DEFAULT_SIGNAL_REPRESENTATION, DigitalSignalRepresentation.HEXADECIMAL.customName)
	}

	private fun configureTypeMap(typeMap: TypeMap) {
		typeMap.register("graph", DigitalGraph::class) { DigitalGraph() }
		typeMap.register("testcase", Testcase::class) { Testcase() }
		typeMap.register("testcases", Testcases::class) { Testcases() }

		typeMap.register("circuitInOut", DigitalCircuitInOutImpl::class) { DigitalCircuitInOutImpl() }
		typeMap.register("subCircuitPort", SubCircuitPort::class) { SubCircuitPort() }
		typeMap.register("digitalNet", DigitalNet::class) { DigitalNet() }

		typeMap.register("triStateBufferGate", TriStateBufferGate::class) { TriStateBufferGate() }

		typeMap.register("notGate", { it is UnaryLogicGate && it.gateType == Not }) { UnaryLogicGate.notGate() }
		typeMap.register("bufferGate", { it is UnaryLogicGate && it.gateType == Buffer }) { UnaryLogicGate.bufferGate() }

		typeMap.register("andGate", { it is NonUnaryLogicGate && it.gateType == And }) { NonUnaryLogicGate.andGate() }
		typeMap.register("nandGate", { it is NonUnaryLogicGate && it.gateType == Nand }) { NonUnaryLogicGate.nandGate() }
		typeMap.register("orGate", { it is NonUnaryLogicGate && it.gateType == Or }) { NonUnaryLogicGate.orGate() }
		typeMap.register("norGate", { it is NonUnaryLogicGate && it.gateType == Nor }) { NonUnaryLogicGate.norGate() }
		typeMap.register("xorGate", { it is NonUnaryLogicGate && it.gateType == Xor }) { NonUnaryLogicGate.xorGate() }
		typeMap.register("xnorGate", { it is NonUnaryLogicGate && it.gateType == Xnor }) { NonUnaryLogicGate.xnorGate() }

		typeMap.register("switch", Switch::class) { Switch() }
		typeMap.register("dipSwitch", DipSwitch::class) { DipSwitch() }
		typeMap.register("clock", Clock::class) { Clock() }
		typeMap.register("led", LED::class) { LED() }
		typeMap.register("rgbLed", RgbLED::class) { RgbLED() }
		typeMap.register("sevenSegmentDisplay", SevenSegmentDisplay::class) { SevenSegmentDisplay() }
		typeMap.register("sixteenSegmentDisplay", SixteenSegmentDisplay::class) { SixteenSegmentDisplay() }
		typeMap.register("bidirectionalSplitter", BidirectionalSplitter::class) { BidirectionalSplitter() }
		typeMap.register("splitter", Splitter::class) { Splitter() }
		typeMap.register("concentrator", Concentrator::class) { Concentrator() }
		typeMap.register("constant", Constant::class) { Constant() }
		typeMap.register("probe", Probe::class) { Probe() }
		typeMap.register("ram", RAM::class) { RAM() }
        typeMap.register("synchronousRam", SynchronousRAM::class) { SynchronousRAM() }
        typeMap.register("asynchronousRam", AsynchronousRAM::class) { AsynchronousRAM() }
		typeMap.register("rom", ROM::class) { ROM() }
		typeMap.register("delay", DelayGate::class) { DelayGate() }
		typeMap.register("tunnel", Tunnel::class) { Tunnel() }
		typeMap.register("ledMatrix", LEDMatrix::class) { LEDMatrix() }
		typeMap.register("random", Random::class) { Random() }
		typeMap.register("keyboard", Keyboard::class) { Keyboard() }
		typeMap.register("terminal", Terminal::class) { Terminal() }
		typeMap.register("break", Break::class) { Break() }
		typeMap.register("pullResistor", PullResistor::class) { PullResistor() }
		typeMap.register("transistor", Transistor::class) { Transistor() }
		typeMap.register("ground", Ground::class) { Ground() }
		typeMap.register("power", Power::class) { Power() }
		typeMap.register("joystick", Joystick::class) { Joystick() }
		typeMap.register("realSwitch", RealSwitch::class) { RealSwitch() }
		typeMap.register("bitExtender", BitExtender::class) { BitExtender() }
		typeMap.register("buzzer", Buzzer::class) { Buzzer() }
		typeMap.register("doubleThrowSwitch", DoubleThrowSwitch::class) { DoubleThrowSwitch() }
		typeMap.register("lookupTable", LookupTable::class) { LookupTable() }
		typeMap.register("wireTap", WireTap::class) { WireTap() }
		typeMap.register("wireTapConfig", WireTapConfig::class) { WireTapConfig() }
		typeMap.register("fixedPointConfig", FixedPointConfig::class) { FixedPointConfig() }
		typeMap.register("powerOnReset", PowerOnReset::class) { PowerOnReset() }
		typeMap.register("counter", Counter::class) { Counter() }

		typeMap.register("truthTable", TruthTable::class) { TruthTable() }
		typeMap.register("truthTableInputColumn", TruthTableInputColumn::class) { TruthTableInputColumn() }
		typeMap.register("truthTableOutputColumn", TruthTableOutputColumn::class) { TruthTableOutputColumn() }
		typeMap.register("truthTableLibraryItem", TruthTableLibraryItem::class) { TruthTableLibraryItem() }
		typeMap.register("expression", BooleanExpressionStorable::class) { BooleanExpressionStorable() }
		typeMap.register("expressionLibraryItem", BooleanExpressionLibraryItem::class) { BooleanExpressionLibraryItem() }
		typeMap.register("memory", MemoryStorable::class) { MemoryStorable() }
		typeMap.register("memoryLibraryItem", MemoryLibraryItem::class) { MemoryLibraryItem() }

		typeMap.register("fsmDrawing", FSMDrawing::class) { FSMDrawing() }
		typeMap.register("fsmLibraryItem", FSMLibraryItem::class) { FSMLibraryItem() }
		typeMap.register("fsmState", FSMState::class) { FSMState() }
		typeMap.register("fsmTransition", FSMTransition::class) { FSMTransition() }

		typeMap.register("srFlipFlop", SRFlipFlop::class) { SRFlipFlop() }
		typeMap.register("dFlipFlop", DFlipFlop::class) { DFlipFlop() }
		typeMap.register("jkFlipFlop", JKFlipFlop::class) { JKFlipFlop() }
		typeMap.register("tFlipFlop", TFlipFlop::class) { TFlipFlop() }

		// Analog
		typeMap.register("analogGraph", AnalogGraph::class) { AnalogGraph() }
		typeMap.register("analogNet", AnalogNet::class) { AnalogNet() }
		typeMap.register("lightBulb", LightBulb::class) { LightBulb() }
		typeMap.register("battery", Battery::class) { Battery() }
		typeMap.register("currentSource", CurrentSource::class) { CurrentSource() }
		typeMap.register("resistor", Resistor::class) { Resistor() }
		typeMap.register("capacitor", Capacitor::class) { Capacitor() }
		typeMap.register("analogSwitch", AnalogSwitch::class) { AnalogSwitch() }
		typeMap.register("analogGround", AnalogGround::class) { AnalogGround() }
		typeMap.register("analogTransistor", AnalogTransistor::class) { AnalogTransistor() }
		typeMap.register("analogInOut", AnalogCircuitInOut::class) { AnalogCircuitInOut() }
		typeMap.register("analogPower", AnalogPower::class) { AnalogPower() }
		typeMap.register("analogOscilloscopeProbe", AnalogOscilloscopeProbeVertice::class) { AnalogOscilloscopeProbeVertice() }
		typeMap.register("inductor", Inductor::class) { Inductor() }
		typeMap.register("analogDTS", AnalogDoubleThrowSwitch::class) { AnalogDoubleThrowSwitch() }
		typeMap.register("analogRelay", AnalogRelay::class) { AnalogRelay() }
		typeMap.register("diode", Diode::class) { Diode() }
		typeMap.register("analogLED", AnalogLED::class) { AnalogLED() }
		typeMap.register("acVoltageSource", ACVoltageSource::class) { ACVoltageSource() }
		typeMap.register("opAmp", OpAmp::class) { OpAmp() }
	}

	private fun registerGraphParamTypes() {
		GraphParamTypeRegistry.register(BitWidthGraphParamType.name) { BitWidthGraphParamType }
		GraphParamTypeRegistry.register(LightColorGraphParamType.name) { LightColorGraphParamType }
	}

	private fun registerGraphTypes() {
		GraphModelModule.defaultGraphType = AntaresGraphTypes.Digital
		GraphModelModule.graphTypeRegistry.clear()
		GraphModelModule.graphTypeRegistry.register(AntaresGraphTypes.Digital, asDefault = true)
		GraphModelModule.graphTypeRegistry.register(AntaresGraphTypes.Analog)
	}
}