package io.antarescircuit.antares.view.module

import io.antarescircuit.antares.AntaresAuthorizations
import io.antarescircuit.antares.model.AntaresGraphTypes.Analog
import io.antarescircuit.antares.model.AntaresGraphTypes.Digital
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.analog.AnalogCircuitInOut
import io.antarescircuit.antares.model.analog.AnalogGraph
import io.antarescircuit.antares.model.flipflop.DFlipFlop
import io.antarescircuit.antares.model.flipflop.JKFlipFlop
import io.antarescircuit.antares.model.flipflop.SRFlipFlop
import io.antarescircuit.antares.model.flipflop.TFlipFlop
import io.antarescircuit.antares.model.fsm.FSMState
import io.antarescircuit.antares.model.fsm.FSMTransition
import io.antarescircuit.antares.model.gate.NonUnaryLogicGateType.*
import io.antarescircuit.antares.model.gate.UnaryLogicGateType.Buffer
import io.antarescircuit.antares.model.gate.UnaryLogicGateType.Not
import io.antarescircuit.antares.model.inout.DigitalCircuitInOutImpl
import io.antarescircuit.antares.model.module.AntaresModelModule
import io.antarescircuit.antares.model.net.TransistorType
import io.antarescircuit.antares.model.plexer.Multiplexer
import io.antarescircuit.antares.model.codec.Decoder
import io.antarescircuit.antares.model.codec.PriorityEncoder
import io.antarescircuit.antares.model.plexer.Demultiplexer
import io.antarescircuit.antares.model.register.Register
import io.antarescircuit.antares.model.register.ShiftRegister
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalNotation
import io.antarescircuit.antares.model.testcase.Testcase
import io.antarescircuit.antares.view.AntaresExecutionAnimationFactory
import io.antarescircuit.antares.view.AntaresGraphNavigationViewControllerExtension
import io.antarescircuit.antares.view.DigitalComponentViewDrawer
import io.antarescircuit.antares.view.DigitalGraphView
import io.antarescircuit.antares.view.addressable.LookupTableView
import io.antarescircuit.antares.view.addressable.AsynchronousRAMView
import io.antarescircuit.antares.view.addressable.RAMView
import io.antarescircuit.antares.view.addressable.ROMView
import io.antarescircuit.antares.view.addressable.SynchronousRAMView
import io.antarescircuit.antares.view.analog.*
import io.antarescircuit.antares.view.app.AntaresGraphViewService
import io.antarescircuit.antares.view.app.AutoAdjustBitWidth
import io.antarescircuit.antares.view.arithmetic.BitExtenderView
import io.antarescircuit.view.arithmetic.AdderView
import io.antarescircuit.view.arithmetic.SubtractorView
import io.antarescircuit.view.arithmetic.MultiplierView
import io.antarescircuit.view.arithmetic.DividerView
import io.antarescircuit.view.arithmetic.ShifterView
import io.antarescircuit.view.arithmetic.ComparatorView
import io.antarescircuit.view.arithmetic.NegatorView
import io.antarescircuit.antares.view.arithmetic.CounterView
import io.antarescircuit.antares.view.arithmetic.RandomView
import io.antarescircuit.antares.view.container.DigitalPortViewComponent
import io.antarescircuit.antares.view.container.DilCase
import io.antarescircuit.antares.view.container.DilCaseDragDestinationHighlight
import io.antarescircuit.antares.view.figure.*
import io.antarescircuit.antares.view.find.DigitalGraphViewSearch
import io.antarescircuit.antares.view.flipflop.DFlipFlopView
import io.antarescircuit.antares.view.flipflop.JKFlipFlopView
import io.antarescircuit.antares.view.flipflop.SRFlipFlopView
import io.antarescircuit.antares.view.flipflop.TFlipFlopView
import io.antarescircuit.antares.view.gate.*
import io.antarescircuit.antares.view.inout.AbstractCircuitInOutView
import io.antarescircuit.antares.view.inout.DigitalCircuitInOutView
import io.antarescircuit.antares.view.input.*
import io.antarescircuit.antares.view.metagraph.AntaresMetaGraphService
import io.antarescircuit.antares.view.net.*
import io.antarescircuit.antares.view.net.tunnel.TunnelView
import io.antarescircuit.antares.view.net.tunnel.TunnelViewFace
import io.antarescircuit.antares.view.oscilloscope.AnalogOscilloscopeProbeVerticeView
import io.antarescircuit.antares.view.oscilloscope.AntaresOscilloscopeViewFactory
import io.antarescircuit.antares.view.oscilloscope.DigitalVerticeViewNameStrategy
import io.antarescircuit.antares.view.output.*
import io.antarescircuit.antares.view.plexer.MultiplexerView
import io.antarescircuit.antares.view.codec.DecoderView
import io.antarescircuit.antares.view.codec.PriorityEncoderView
import io.antarescircuit.antares.view.plexer.DemultiplexerView
import io.antarescircuit.antares.view.port.AbstractAntaresPortView
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.antares.view.port.DigitalPortViewFactory
import io.antarescircuit.antares.view.register.RegisterView
import io.antarescircuit.antares.view.register.ShiftRegisterView
import io.antarescircuit.antares.view.signal.DigitalSignalSourceControlView
import io.antarescircuit.antares.view.symbolstyle.CurrentSymbolStyle
import io.antarescircuit.antares.view.symbolstyle.CurrentSymbolStyleToString
import io.antarescircuit.antares.view.symbolstyle.SymbolStyle
import io.antarescircuit.jabbah.animation.AnimationModule
import io.antarescircuit.jabbah.base.AbstractModule
import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.help.HelpId
import io.antarescircuit.jabbah.base.help.HelpSource
import io.antarescircuit.jabbah.base.help.HelpSourceRegistry
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.draw.ApplicationContextHolder
import io.antarescircuit.jabbah.draw.drawable.DrawableDrawer
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.Style
import io.antarescircuit.jabbah.draw.style.Themes
import io.antarescircuit.jabbah.edit.*
import io.antarescircuit.jabbah.edit.drag.DragDestinationHighlightFactoryRegistry
import io.antarescircuit.jabbah.edit.drag.EditDragModule
import io.antarescircuit.jabbah.edit.figure.FigureProvider
import io.antarescircuit.jabbah.edit.figure.FigureRegistry
import io.antarescircuit.jabbah.edit.highlight.EditHighlightModule
import io.antarescircuit.jabbah.edit.model.rectangle.AbstractRectangularComponent
import io.antarescircuit.jabbah.edit.model.rectangle.RectangularBelowSelectionModel
import io.antarescircuit.jabbah.edit.model.rectangle.RectangularHandleSelectionModel
import io.antarescircuit.jabbah.edit.model.rectangle.RectangularReplaceSelectionModel
import io.antarescircuit.jabbah.edit.model.text.LabelComponent
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.module.EditModule
import io.antarescircuit.jabbah.edit.select.*
import io.antarescircuit.jabbah.edit.snap.ComponentSnapper
import io.antarescircuit.jabbah.edit.style.EditStyleType
import io.antarescircuit.jabbah.edit.style.EditTheme
import io.antarescircuit.jabbah.edit.view.AttentionDrawerImpl
import io.antarescircuit.jabbah.edit.view.DrawingViewImpl
import io.antarescircuit.jabbah.graph.container.OriginIndicator
import io.antarescircuit.jabbah.graph.library.*
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.module.GraphModule
import io.antarescircuit.jabbah.graph.view.EdgeView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.GraphViewFactory
import io.antarescircuit.jabbah.graph.view.app.GraphViewAppService
import io.antarescircuit.jabbah.graph.view.graph.GraphViewImpl
import io.antarescircuit.jabbah.graph.view.module.GraphViewModule
import io.antarescircuit.jabbah.graph.view.net.edge.DragEdgePointHighlight
import io.antarescircuit.jabbah.graph.view.net.edge.EdgeViewBelowSelectionModel
import io.antarescircuit.jabbah.graph.view.net.edge.EdgeViewReplaceSelectionModel
import io.antarescircuit.jabbah.graph.view.oscilloscope.AbstractSignalHistoryDrawer
import io.antarescircuit.jabbah.graph.view.style.GraphTheme
import io.antarescircuit.jabbah.graph.view.vertice.RectangularVerticeViewBelowSelectionModel
import io.antarescircuit.jabbah.graph.view.vertice.RectangularVerticeViewSelectionModel
import io.antarescircuit.jabbah.io.IOModule
import io.antarescircuit.jabbah.io.TypeMap

/**
 * Module definitions for the [io.antarescircuit.antares.view]
 */
object AntaresViewModule : AbstractModule() {

	private const val CONSTANT = "Constant"
	private const val BIDIRECTIONAL_SPLITTER = "BidirectionalSplitter"
	private const val SPLITTER = "Splitter"
	private const val CONCENTRATOR = "Concentrator"
	private const val PROBE = "Probe"
	const val TUNNEL = "Tunnel"
	private const val BREAK = "Break"
	private const val PULL_RESISTOR = "PullResistor"
	private const val TRANSISTOR = "Transistor"
	private const val TRANSISTOR_N = "TransistorN"
	private const val TRANSISTOR_P = "TransistorP"
	private const val GROUND = "Ground"
	private const val POWER = "Power"
	private const val WIRE_TAP = "WireTap"
	private const val POWER_ON_RESET = "PowerOnReset"

	private const val AND = "AND"
	private const val OR = "OR"
	private const val NOT = "NOT"
	private const val NAND = "NAND"
	private const val NOR = "NOR"
	private const val XOR = "XOR"
	private const val XNOR = "XNOR"
	private const val BUFFER = "Buffer"
	private const val TRISTATE_BUFFER = "TriStateBuffer"
	private const val DELAY = "Delay"

	private const val INPUT = "Input"
	private const val INPUT_OUTPUT = "InputOutput"
	private const val SWITCH = "Switch"
	private const val IMAGE_SWITCH = "ImageSwitch"
	private const val DIP_SWITCH = "DipSwitch"
	private const val CLOCK = "Clock"
	private const val KEYBOARD = "Keyboard"
	private const val TERMINAL = "Terminal"
	private const val VIDEO_RAM = "VideoRam"
	private const val JOYSTICK = "Joystick"
	private const val REAL_SWITCH = "RealSwitch"
	private const val DOUBLE_THROW_SWITCH = "DoubleThrowSwitch"

	private const val OUTPUT = "Output"
	private const val OUTPUT_INPUT = "OutputInput"
	private const val LED = "LED"
	private const val RGB_LED = "RgbLED"
	private const val SEVEN_SEGMENT_DISPLAY = "SevenSegmentDisplay"
	private const val SIXTEEN_SEGMENT_DISPLAY = "SixteenSegmentDisplay"
	private const val LED_MATRIX = "LEDMatrix"
	private const val BUZZER = "Buzzer"

	private const val ROM = "ROM"
	private const val RAM = "RAM"
    private const val SYNCHRONOUS_RAM = "SynchronousRAM"
    private const val ASYNCHRONOUS_RAM = "AsynchronousRAM"
	private const val LUT = "LUT"
	private const val REGISTER = "Register"
    private const val SHIFT_REGISTER = "ShiftRegister"

	private const val RANDOM = "Random"
	private const val BIT_EXTENDER = "BitExtender"
    private const val ADDER = "Adder"
    private const val SUBTRACTOR = "Subtractor"
    private const val MULTIPLIER = "Multiplier"
    private const val DIVIDER = "Divider"
    private const val SHIFTER = "Shifter"
    private const val COMPARATOR = "Comparator"
    private const val NEGATOR = "Negator"
	private const val COUNTER = "Counter"

	private const val SR_FLIP_FLOP = "SRFlipFlop"
	private const val D_FLIP_FLOP = "DFlipFlop"
	private const val JK_FLIP_FLOP = "JKFlipFlop"
	private const val T_FLIP_FLOP = "TFlipFlop"

	private const val MULTIPLEXER = "Multiplexer"
    private const val DECODER = "Decoder"
    private const val PRIORITY_ENCODER = "PriorityEncoder"
    private const val DEMULTIPLEXER = "Demultiplexer"

	// Analog

	private const val LIGHT_BULB = "LightBulb"
	private const val BATTERY = "Battery"
	private const val CURRENT_SOURCE = "CurrentSource"
	private const val RESISTOR = "Resistor"
	private const val ANALOG_SWITCH = "AnalogSwitch"
	private const val ANALOG_DOUBLE_THROW_SWITCH = "AnalogDoubleThrowSwitch"
	private const val ANALOG_GROUND = "AnalogGround"
	private const val ANALOG_TRANSISTOR_N = "AnalogTransistorN"
	private const val ANALOG_TRANSISTOR_P = "AnalogTransistorP"
	private const val ANALOG_INPUT = "AnalogInput"
	private const val ANALOG_OUTPUT = "AnalogOutput"
	private const val ANALOG_POWER = "AnalogPower"
	private const val CAPACITOR = "Capacitor"
	private const val INDUCTOR = "Inductor"
	private const val ANALOG_RELAY = "AnalogRelay"
	private const val ANALOG_DIODE = "AnalogDiode"
	private const val ANALOG_LED = "AnalogLED"
	private const val AC_VOLTAGE_SOURCE = "ACVoltageSource"
	private const val OP_AMP = "OpAmp"

	val currentSymbolStyle: CurrentSymbolStyle by lazy {CurrentSymbolStyle() }

	override fun initialize() {
		Translations.addBundle("antares")

		// Overwritten to change the [DrawableDrawer]
		EditModule.drawingViewFactory = object : DrawingViewFactory {
			override fun <C : Component, T : Drawing<C>> create(
				drawing: T,
				contextHolder: ApplicationContextHolder?,
				displayGlobalMessages: Boolean,
				name: String
			): DrawingView<C, T> {
				val drawingView = DrawingViewImpl(drawing, applicationContextHolder = contextHolder, displayGlobalMessages = displayGlobalMessages, name = name)
				@Suppress("UNCHECKED_CAST")
				drawingView.addDrawableDrawer(DigitalComponentViewDrawer() as DrawableDrawer<C>)
				return drawingView
			}
		}

		EditModule.drawingAppService = AntaresGraphViewService()

		EditModule.attentionDrawerFactory = { signal ->
			if (signal is DigitalSignal) {
				AttentionDrawerImpl(color = Themes.get<GraphTheme>().selection.color.foregroundColor)
			} else {
				AttentionDrawerImpl()
			}
		}

		EditModule.drawingViewSearchFactory = { DigitalGraphViewSearch() }

		GraphViewModule.graphViewFactory = object : GraphViewFactory {

			override fun create(name: TranslatableText?): GraphView =
				DigitalGraphView(name ?: TranslatableText(Translations.getString("graph.name.unknown")))

			override fun create(model: Graph): GraphView =
				when (model.type) {
					Digital -> DigitalGraphView(model as DigitalGraph)
					Analog -> AnalogGraphView(model as AnalogGraph)
					else -> GraphViewImpl(model)
				}
		}

		GraphViewModule.graphViewAppService = EditModule.drawingAppService as GraphViewAppService
		GraphViewModule.portViewFactory = DigitalPortViewFactory(DrawStyleModule.styleProvider)
		GraphViewModule.oscilloscopeViewFactory = AntaresOscilloscopeViewFactory()
		GraphViewModule.verticeViewNameStrategy = DigitalVerticeViewNameStrategy()
		GraphViewModule.setEdgeViewFactory(AntaresEdgeViewFactory(DrawStyleModule.styleProvider))
		GraphViewModule.setNodeViewFactory(AntaresNodeViewFactory(
			DrawStyleModule.styleProvider))
		GraphViewModule.graphNavigationViewControllerExtension = { AntaresGraphNavigationViewControllerExtension(it) }
		GraphViewModule.graphViewExecutionAnimationFactory = AntaresExecutionAnimationFactory()
		GraphViewModule.metaGraphService = AntaresMetaGraphService()
		GraphViewModule.netViewElementColorProvider = DigitalNetViewElementColorProvider
		GraphViewModule.connectionEstablishedHandler = AutoAdjustBitWidth

		GraphModule.require()
		AnimationModule.require()
		AntaresModelModule.require()

		customizeProperties(BaseModule.properties)

		configureTypeMap(IOModule.typeMap)
		configureSelectionModels(EditSelectModule.selectionModelFactory)
		configureHighlightModels(EditHighlightModule.highlightModelFactory)
		configureDragDestinationHighlights(EditDragModule.dragDestinationHighlightFactoryRegistry)

		registerBaseLibraryElements(LibraryModule.baseLibraryElementRepository)

		registerFigures()
		registerHelpSources()

		AntaresAuthorizations.define()
	}

	override fun resetDependencies() {
		FigureRegistry.clear()
		GraphModule.reset()
		AnimationModule.reset()
		AntaresModelModule.reset()
	}

	private fun customizeProperties(properties: Properties) {
		properties.set(Look.PROP_FILL_BASIC_COMPONENTS, true)
		Look.initialize(BaseModule.eventBus)

		properties.set(Style.PROP_FOREGROUND_COLOR, Themes.get<GraphTheme>().vertice.color.foregroundColor)
		properties.set(Style.PROP_BACKGROUND_COLOR, Themes.get<GraphTheme>().vertice.color.backgroundColor)
		properties.set(Style.PROP_TEXT_COLOR, Themes.get<GraphTheme>().vertice.color.textColor)
		properties.set(Style.PROP_STROKE, Themes.get<GraphTheme>().vertice.stroke)
		properties.set(Style.PROP_FONT, Themes.get<GraphTheme>().vertice.font)

		properties.set(Grid.PROP_GRID_DEFAULT_DISTANCE, Look.GRID)
		properties.set(Grid.PROP_GRID_DEFAULT_PAINT_FACTOR, 2)
		properties.set(Grid.PROP_GRID_MIN_DISTANCE, 12)

		properties.set(ComponentSnapper.PROP_SNAP_HIGHLIGHT_COLOR, Themes.get<EditTheme>().snap.color.foregroundColor)
		properties.set(ComponentSnapper.PROP_SNAP_HIGHLIGHT_STROKE,Themes.get<EditTheme>().snap.stroke)

		properties.set(OriginIndicator.PROP_SELECTION_COLOR, Themes.get<GraphTheme>().selection.color.foregroundColor)

		properties.set(Handle.PROP_BORDER_COLOR, Themes.get<GraphTheme>().selection.color.foregroundColor)
		properties.set(Handle.PROP_FILL_COLOR, Themes.get<GraphTheme>().selection.color.backgroundColor)

		properties.set(DragEdgePointHighlight.PROP_COLOR, Themes.get<GraphTheme>().selection.color.foregroundColor)

		properties.set(EdgeView.PROP_MIN_EDGE_VIEW_LENGTH, AbstractAntaresPortView.LENGTH + 5)
		properties.set(DigitalEdgeView.PROP_WIDE_BUS_STROKE, true)

		properties.set(AbstractCircuitInOutView.PROP_INPUT_ICON_PATH, "/img/input.png")
		properties.set(AbstractCircuitInOutView.PROP_OUTPUT_ICON_PATH, "/img/output.png")
		properties.set(AbstractCircuitInOutView.PROP_INOUT_ICON_PATH, "/img/inout.png")
		properties.set(SwitchView.PROP_ICON_PATH, "/img/switch.png")
		properties.set(ImageSwitchView.PROP_ICON_PATH, "/img/switch.png")
		properties.set(DipSwitchView.PROP_ICON_PATH, "/img/dip-switch.png")
		properties.set(ProbeView.PROP_ICON_PATH, "/img/probe.png")
		properties.set(LEDView.PROP_ICON_PATH, "/img/led.png")
		properties.set(RgbLEDView.PROP_ICON_PATH, "/img/rgb-led.png")
		properties.set(LEDMatrixView.PROP_ICON_PATH, "/img/led-matrix.png")
		properties.set(SevenSegmentDisplayView.PROP_ICON_PATH, "/img/7segment.png")
		properties.set(SixteenSegmentDisplayView.PROP_ICON_PATH, "/img/16segment.png")
		properties.set(TerminalView.PROP_ICON_PATH, "/img/terminal.png")
		properties.set(KeyboardView.PROP_ICON_PATH, "/img/keyboard.png")
		properties.set(ClockView.PROP_ICON_PATH, "/img/clock.png")
		properties.set(JoystickView.PROP_ICON_PATH, "/img/joystick.png")
		properties.set(VideoRamView.PROP_ICON_PATH, "/img/videoram.png")
		properties.set(ROMView.PROP_ICON_PATH, "/img/rom.png")
		properties.set(RAMView.PROP_ICON_PATH, "/img/ram.png")

		properties.set(LightBulbView.PROP_ICON_PATH, "/img/light-bulb.png")
		properties.set(AnalogSwitchView.PROP_ICON_PATH, "/img/real-switch.png")
		properties.set(AnalogDoubleThrowSwitchView.PROP_ICON_PATH, "/img/double-throw-switch.png")
		//properties.set(AnalogLEDView.PROP_ICON_PATH, "/img/analog-led-ieee.png")
		properties.set(AnalogLEDView.PROP_ICON_PATH, "/img/analog-led-ieee.png")
		properties.set(AnalogLEDView.PROP_DRAW_HALO, true)

		properties.set(LogicGateView.PROP_DATA_FLOW_ENABLED, true)
		properties.set(AbstractTransistorView.PROP_TRANSISTOR_CIRCLE, true)
		properties.set(AbstractTransistorView.PROP_TRANSISTOR_PORT_NAMES, true)

		properties.set(LightColor.PROP_DEFAULT_LIGHT_COLOR, LightColor.RED.customName)
		properties.set(DigitalSignalNotation.PROP_DIGITAL_SIGNAL_NOTATION, DigitalSignalNotation.BASE_SUBSCRIPT.customName)
		properties.set(TunnelViewFace.PROP_TUNNEL_FACE, TunnelViewFace.ARROW.customName)

		properties.set(AbstractSignalHistoryDrawer.PROP_FILL_SIGNAL, true)
		properties.set(SymbolStyle.PROP_SYMBOL_STYLE, SymbolStyle.AMERICAN.customName)
		properties.set(SymbolStyle.PROP_TRI_STATE_ALWAYS_TRIANGLE, false)
		properties.set(TransistorViewSymbol.PROP_TRANSISTOR_SYMBOL, TransistorViewSymbol.Bulk.customName)

		properties.set(AnalogEdgeView.PREF_SPEED, AnalogEdgeView.DEF_SPEED)
		properties.set(CurrentFlowAnimationSpeed.PROP_SPEED, CurrentFlowAnimationSpeed.DEF_SPEED)
		properties.set(CurrentFlowAnimationSpeed.PROP_TURBO, CurrentFlowAnimationSpeed.DEF_TURBO)
	}

	private fun configureTypeMap(typeMap: TypeMap) {
		typeMap.register("circuitInOutView", DigitalCircuitInOutView::class)
		typeMap.register("digitalEdgeView", DigitalEdgeView::class)
		typeMap.register("digitalNodeView", DigitalNodeView::class)
		typeMap.register("digitalPortView", DigitalPortView::class)
		typeMap.register("digitalPortViewComp", DigitalPortViewComponent::class)
		typeMap.register("digitalSignalSourceCV", DigitalSignalSourceControlView::class)

		typeMap.register("andGateView", { it is LogicGateView && it.model.gateType == And }) { LogicGateView.andGateView() }
		typeMap.register("nandGateView", { it is LogicGateView && it.model.gateType == Nand }) { LogicGateView.nandGateView() }
		typeMap.register("orGateView", { it is LogicGateView && it.model.gateType == Or }) { LogicGateView.orGateView() }
		typeMap.register("norGateView", { it is LogicGateView && it.model.gateType == Nor }) { LogicGateView.norGateView() }
		typeMap.register("xorGateView", { it is LogicGateView && it.model.gateType == Xor }) { LogicGateView.xorGateView() }
		typeMap.register("xnorGateView", { it is LogicGateView && it.model.gateType == Xnor }) { LogicGateView.xnorGateView() }
		typeMap.register("notGateView", { it is LogicGateView && it.model.gateType == Not }) { LogicGateView.notGateView() }
		typeMap.register("bufferGateView", { it is LogicGateView && it.model.gateType == Buffer }) { LogicGateView.bufferGateView() }

		typeMap.register("triStateBufferGateView", TriStateBufferGateView::class)

		typeMap.register("switchView", SwitchView::class)
		typeMap.register("imageSwitchView", ImageSwitchView::class)
		typeMap.register("dipSwitchView", DipSwitchView::class)
		typeMap.register("clockView", ClockView::class)
		typeMap.register("clockControlView", ClockControlView::class)
		typeMap.register("ledView", LEDView::class)
		typeMap.register("RgbLedView", RgbLEDView::class)
		typeMap.register("sevenSegmentDisplayView", SevenSegmentDisplayView::class)
		typeMap.register("sixteenSegmentDisplayView", SixteenSegmentDisplayView::class)
		typeMap.register("bidirectionalSplitterView", BidirectionalSplitterView::class)
		typeMap.register("splitterView", SplitterView::class)
		typeMap.register("concentratorView", ConcentratorView::class)
		typeMap.register("constantView", ConstantView::class)
		typeMap.register("probeView", ProbeView::class)
		typeMap.register("ramView", RAMView::class)
        typeMap.register("synchronousRamView", SynchronousRAMView::class)
        typeMap.register("asynchronousRamView", AsynchronousRAMView::class)
		typeMap.register("romView", ROMView::class)
		typeMap.register("delayView", DelayGateView::class)
		typeMap.register("tunnelView", TunnelView::class)
		typeMap.register("ledMatrixView", LEDMatrixView::class)
		typeMap.register("randomView", RandomView::class)
		typeMap.register("keyboardView", KeyboardView::class)
		typeMap.register("terminalView", TerminalView::class)
		typeMap.register("breakView", BreakView::class)
		typeMap.register("pullResistorView", PullResistorView::class)
		typeMap.register("transistorView", TransistorView::class)
		typeMap.register("groundView", GroundView::class)
		typeMap.register("powerView", PowerView::class)
		typeMap.register("joystickView", JoystickView::class)
		typeMap.register("realSwitchView", RealSwitchView::class)
		typeMap.register("bitExtenderView", BitExtenderView::class)
		typeMap.register("buzzerView", BuzzerView::class)
		typeMap.register("videoRamView", VideoRamView::class)
		typeMap.register("doubleThrowSwitchView", DoubleThrowSwitchView::class)
		typeMap.register("lookupTableView", LookupTableView::class)
		typeMap.register("wireTapView", WireTapView::class)
		typeMap.register("powerOnResetView", PowerOnResetView::class)
        typeMap.register("adderView", AdderView::class)
        typeMap.register("subtractorView", SubtractorView::class)
        typeMap.register("multiplierView", MultiplierView::class)
        typeMap.register("dividerView", DividerView::class)
        typeMap.register("shifterView", ShifterView::class)
        typeMap.register("comparatorView", ComparatorView::class)
        typeMap.register("negatorView", NegatorView::class)
		typeMap.register("counterView", CounterView::class)
		typeMap.register("registerView", RegisterView::class)
        typeMap.register("shiftRegisterView", ShiftRegisterView::class)

		typeMap.register("srFlipFlopView", SRFlipFlopView::class)
		typeMap.register("dFlipFlopView", DFlipFlopView::class)
		typeMap.register("jkFlipFlopView", JKFlipFlopView::class)
		typeMap.register("tFlipFlopView", TFlipFlopView::class)

		typeMap.register("graphView", DigitalGraphView::class)
		typeMap.register("dilCase", DilCase::class)

		typeMap.register("andGateShape", AndGateFigure::class)
		typeMap.register("orGateShape", OrGateFigure::class)
		typeMap.register("xorGateShape", XorGateFigure::class)
		typeMap.register("notGateShape", NotGateFigure::class)

		typeMap.register("multiplexerView", MultiplexerView::class)
        typeMap.register("decoderView", DecoderView::class)
        typeMap.register("priorityEncoderView", PriorityEncoderView::class)
        typeMap.register("demultiplexerView", DemultiplexerView::class)

		// Analog

		typeMap.register("analogGraphView", AnalogGraphView::class)
		typeMap.register("analogEdgeView", AnalogEdgeView::class)
		typeMap.register("analogOscilloscopeProbeView", AnalogOscilloscopeProbeVerticeView::class)
		typeMap.register("lightBulbView", LightBulbView::class)
		typeMap.register("batteryView", BatteryView::class)
		typeMap.register("capacitorView", CapacitorView::class)
		typeMap.register("currentSourceView", CurrentSourceView::class)
		typeMap.register("resistorView", ResistorView::class)
		typeMap.register("analogSwitchView", AnalogSwitchView::class)
		typeMap.register("analogDoubleThrowSwitchView", AnalogDoubleThrowSwitchView::class)
		typeMap.register("analogNodeView", AnalogNodeView::class)
		typeMap.register("analogGroundView", AnalogGroundView::class)
		typeMap.register("analogTransistorView", AnalogTransistorView::class)
		typeMap.register("analogCircuitInOutView", AnalogCircuitInOutView::class)
		typeMap.register("analogPowerView", AnalogPowerView::class)
		typeMap.register("inductorView", InductorView::class)
		typeMap.register("analogRelayView", AnalogRelayView::class)
		typeMap.register("diodeView", DiodeView::class)
		typeMap.register("analogLEDView", AnalogLEDView::class)
		typeMap.register("analogLEDControlView", AnalogLEDControlView::class)
		typeMap.register("analogPushButtonSwitchView", AnalogPushButtonSwitchView::class)
		typeMap.register("acVoltageSourceView", ACVoltageSourceView::class)
		typeMap.register("opAmpView", OpAmpView::class)

	}

	private fun configureSelectionModels(factory: SelectionModelFactory) {
		factory.register(SelectionDrawingStrategy.REPLACE, DigitalNodeView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, DigitalPortViewComponent::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, DigitalSignalSourceControlView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, LabelComponent::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, DigitalEdgeView::class) { EdgeViewReplaceSelectionModel(it as EdgeView<*>) }
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogEdgeView::class) { EdgeViewReplaceSelectionModel(it as EdgeView<*>) }

		factory.register(SelectionDrawingStrategy.REPLACE, BidirectionalSplitterView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, SplitterView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, ConcentratorView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, ProbeView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, ConstantView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, TunnelView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, BreakView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, PullResistorView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, TransistorView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, GroundView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, PowerView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, WireTapView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, PowerOnResetView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, LogicGateView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, TriStateBufferGateView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, DelayGateView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, SwitchView::class) { RectangularVerticeViewSelectionModel(it as SwitchView) }
		factory.register(SelectionDrawingStrategy.REPLACE, ImageSwitchView::class) { RectangularVerticeViewSelectionModel(it as ImageSwitchView) }
		factory.register(SelectionDrawingStrategy.REPLACE, DipSwitchView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, ClockView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, ClockControlView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, DigitalCircuitInOutView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, KeyboardView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, TerminalView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, JoystickView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, RealSwitchView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, VideoRamView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, DoubleThrowSwitchView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, LEDView::class) { LEDViewSelectionModel(it as LEDView) }
		factory.register(SelectionDrawingStrategy.REPLACE, RgbLEDView::class) { LEDViewSelectionModel(it as RgbLEDView) }
		factory.register(SelectionDrawingStrategy.REPLACE, SevenSegmentDisplayView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, SixteenSegmentDisplayView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, LEDMatrixView::class) { LEDMatrixViewSelectionModel(it as LEDMatrixView) }
		factory.register(SelectionDrawingStrategy.REPLACE, BuzzerView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, ROMView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, RAMView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, SynchronousRAMView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, AsynchronousRAMView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, LookupTableView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, RegisterView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, ShiftRegisterView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, RandomView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, BitExtenderView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, AdderView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, SubtractorView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, MultiplierView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, DividerView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, ShifterView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, ComparatorView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, NegatorView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, CounterView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.BELOW, DilCase::class) { RectangularBelowSelectionModel(it as AbstractRectangularComponent) }
		factory.register(SelectionDrawingStrategy.ABOVE, DilCase::class) { RectangularHandleSelectionModel(it as AbstractRectangularComponent) }
		factory.register(SelectionDrawingStrategy.REPLACE, DilCase::class) { RectangularReplaceSelectionModel(it as AbstractRectangularComponent) }

		factory.register(SelectionDrawingStrategy.REPLACE, AndGateFigure::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, OrGateFigure::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, XorGateFigure::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, NotGateFigure::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, SRFlipFlopView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, DFlipFlopView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, JKFlipFlopView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, TFlipFlopView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, MultiplexerView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, DecoderView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, PriorityEncoderView::class, selectedColorSelectionModelFactory)
        factory.register(SelectionDrawingStrategy.REPLACE, DemultiplexerView::class, selectedColorSelectionModelFactory)


		// Analog
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogOscilloscopeProbeVerticeView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogNodeView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, LightBulbView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, BatteryView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, CapacitorView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, CurrentSourceView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, ResistorView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogSwitchView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogDoubleThrowSwitchView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogGroundView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogTransistorView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogCircuitInOutView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogPowerView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogPushButtonSwitchView::class) { RectangularVerticeViewSelectionModel(it as AnalogPushButtonSwitchView) }
		factory.register(SelectionDrawingStrategy.REPLACE, InductorView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogRelayView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, DiodeView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogLEDView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, AnalogLEDControlView::class) { LEDViewSelectionModel(it as AnalogLEDControlView) }
		factory.register(SelectionDrawingStrategy.REPLACE, ACVoltageSourceView::class, selectedColorSelectionModelFactory)
		factory.register(SelectionDrawingStrategy.REPLACE, OpAmpView::class, selectedColorSelectionModelFactory)

		factory.register(SelectionDrawingStrategy.REPLACE, FSMState::class) { RectangularReplaceSelectionModel(it as AbstractRectangularComponent, RectangularReplaceSelectionModel.DrawStrategy.COMPONENT) }
		factory.register(SelectionDrawingStrategy.REPLACE, FSMTransition::class, selectedColorSelectionModelFactory)
	}

	private fun configureHighlightModels(factory: SelectionModelFactory) {
		factory.register(SelectionDrawingStrategy.BELOW, DigitalEdgeView::class) { EdgeViewBelowSelectionModel(component = it as EdgeView<*>, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, AnalogEdgeView::class) { EdgeViewBelowSelectionModel(component = it as EdgeView<*>, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, LogicGateView::class) { BoxGateViewBelowSelectionModel(component = it as BoxGateView<*>, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, TriStateBufferGateView::class) { BoxGateViewBelowSelectionModel(component = it as BoxGateView<*>, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, DelayGateView::class) { BoxGateViewBelowSelectionModel(component = it as BoxGateView<*>, styleType = EditStyleType.HIGHLIGHT) }

		factory.register(SelectionDrawingStrategy.BELOW, RAMView::class) { BoundingBoxBelowSelectionModel(it, styleType = EditStyleType.HIGHLIGHT) }
        factory.register(SelectionDrawingStrategy.BELOW, SynchronousRAMView::class) { BoundingBoxBelowSelectionModel(it, styleType = EditStyleType.HIGHLIGHT) }
        factory.register(SelectionDrawingStrategy.BELOW, AsynchronousRAMView::class) { BoundingBoxBelowSelectionModel(it, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, ROMView::class) { BoundingBoxBelowSelectionModel(it, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, LookupTableView::class) { BoundingBoxBelowSelectionModel(it, styleType = EditStyleType.HIGHLIGHT) }

		factory.register(SelectionDrawingStrategy.BELOW, PullResistorView::class) { BoundingBoxBelowSelectionModel(it, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, TransistorView::class) { TransistorViewBelowSelectionModel(it as TransistorView, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, AnalogTransistorView::class) { TransistorViewBelowSelectionModel(it as AnalogTransistorView, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, GroundView::class) { BoundingBoxBelowSelectionModel(it, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, PowerView::class) { BoundingBoxBelowSelectionModel(it, styleType = EditStyleType.HIGHLIGHT) }

		factory.register(SelectionDrawingStrategy.BELOW, ResistorView::class) { RectangularVerticeViewBelowSelectionModel(it as ResistorView, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, AnalogPowerView::class) { RectangularVerticeViewBelowSelectionModel(it as AnalogPowerView, styleType = EditStyleType.HIGHLIGHT) }
		factory.register(SelectionDrawingStrategy.BELOW, AnalogGroundView::class) { RectangularVerticeViewBelowSelectionModel(it as AnalogGroundView, styleType = EditStyleType.HIGHLIGHT) }
	}

	private fun configureDragDestinationHighlights(registry: DragDestinationHighlightFactoryRegistry) {
		registry.register(DilCase::class) { DilCaseDragDestinationHighlight(it) }
	}

	private fun registerBaseLibraryElements(repository: BaseLibraryElementRepository) {
		repository.register(CONSTANT, "library.element.Constant", { "/img/constant.png" }, ConstantView::class)
		repository.register(SPLITTER, "library.element.Splitter", { "/img/splitter.png" }, SplitterView::class)
		repository.register(CONCENTRATOR, "library.element.Concentrator", { "/img/concentrator.png" }, ConcentratorView::class)
		repository.register(PROBE, "library.element.Probe", { "/img/probe.png" }, ProbeView::class)
		repository.register(TUNNEL, "library.element.Tunnel", { "/img/tunnel.png" }, TunnelView::class)
		repository.register(BREAK, "library.element.Break", { "/img/break.png" }, BreakView::class)
		repository.register(PULL_RESISTOR, "library.element.PullResistor", { "/img/pull-resistor.png" }, PullResistorView::class)
		// Backward compatibility
		repository.register(TRANSISTOR, "library.element.Transistor", { "/img/transistor.png" }, TransistorView::class)
		repository.register(TRANSISTOR_N, "library.element.Transistor.nType", { "/img/transistor.png" }, HelpId(TransistorView::class.simpleName!!)) {
			TransistorView(TransistorType.N)
		}
		repository.register(TRANSISTOR_P, "library.element.Transistor.pType", { "/img/transistor.png" }, null) {
			TransistorView(TransistorType.P)
		}
		repository.register(GROUND, "library.element.Ground", { "/img/ground.png" }, GroundView::class)
		repository.register(POWER, "library.element.Power", { "/img/power.png" }, PowerView::class)
		repository.register(BIDIRECTIONAL_SPLITTER, "library.element.BidirectionalSplitter", { "/img/splitter.png" }, BidirectionalSplitterView::class)
		repository.register(WIRE_TAP, "library.element.WireTap", { "/img/wire-tap.png" }, WireTapView::class)
		repository.register(POWER_ON_RESET, "library.element.PowerOnReset", { "/img/power-on-reset.png" }, PowerOnResetView::class)

		repository.register(AND,
			"library.element.AndGate",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/and.png",
				SymbolStyle.EUROPEAN to "/img/and-iec.png",
				SymbolStyle.VERBOSE to "/img/and-iec.png"
			))::evaluate,
			And.helpId) { LogicGateView.andGateView() }
		repository.register(OR,
			"library.element.OrGate",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/or.png",
				SymbolStyle.EUROPEAN to "/img/or-iec.png",
				SymbolStyle.VERBOSE to "/img/or-iec.png"
			))::evaluate,
			Or.helpId) { LogicGateView.orGateView() }
		repository.register(NOT,
			"library.element.NotGate",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/not.png",
				SymbolStyle.EUROPEAN to "/img/not-iec.png",
				SymbolStyle.VERBOSE to "/img/not-iec.png"
			))::evaluate,
			Not.helpId) { LogicGateView.notGateView() }
		repository.register(NAND,
			"library.element.NandGate",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/nand.png",
				SymbolStyle.EUROPEAN to "/img/nand-iec.png",
				SymbolStyle.VERBOSE to "/img/nand-iec.png"
			))::evaluate,
			Nand.helpId) { LogicGateView.nandGateView() }
		repository.register(NOR,
			"library.element.NorGate",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/nor.png",
				SymbolStyle.EUROPEAN to "/img/nor-iec.png",
				SymbolStyle.VERBOSE to "/img/nor-iec.png"
			))::evaluate,
			Nor.helpId) { LogicGateView.norGateView() }
		repository.register(XOR,
			"library.element.XorGate",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/xor.png",
				SymbolStyle.EUROPEAN to "/img/xor-iec.png",
				SymbolStyle.VERBOSE to "/img/xor-iec.png"
			))::evaluate,
			Xor.helpId) { LogicGateView.xorGateView() }
		repository.register(XNOR,
			"library.element.XnorGate",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/xnor.png",
				SymbolStyle.EUROPEAN to "/img/xnor-iec.png",
				SymbolStyle.VERBOSE to "/img/xnor-iec.png"
			))::evaluate,
			Xnor.helpId) { LogicGateView.xnorGateView() }
		repository.register(BUFFER,
			"library.element.Buffer",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/buffer.png",
				SymbolStyle.EUROPEAN to "/img/buffer-iec.png",
				SymbolStyle.VERBOSE to "/img/buffer-iec.png"
			))::evaluate,
			Buffer.helpId) { LogicGateView.bufferGateView() }
		repository.register(TRISTATE_BUFFER, "library.element.TriStateBuffer", { "/img/tristate-buffer.png" }, TriStateBufferGateView::class)
		repository.register(DELAY, "library.element.Delay", { "/img/delay.png" }, DelayGateView::class)
		repository.register(INPUT, "library.element.GraphInput", { "/img/input.png" }, HelpId(DigitalCircuitInOutView::class.simpleName!!)) {
			DigitalCircuitInOutView(model = DigitalCircuitInOutImpl(name = "I", portType = PortType.INPUT))
		}
		repository.register(INPUT_OUTPUT, "library.element.GraphInOut", { "/img/inout.png" }, HelpId(DigitalCircuitInOutView::class.simpleName!!)) {
			val inoutView = DigitalCircuitInOutView(model = DigitalCircuitInOutImpl(name = "IO", portType = PortType.INOUT))
			inoutView.orientation = Direction.WEST
			inoutView
		}

		repository.register(SWITCH, "library.element.Toggle", { "/img/switch.png" }, SwitchView::class)
		repository.register(IMAGE_SWITCH, "library.element.ImageToggle", { "/img/switch.png" }, ImageSwitchView::class)
		repository.register(DIP_SWITCH, "library.element.DipSwitch", { "/img/dip-switch.png" }, DipSwitchView::class)
		repository.register(CLOCK, "library.element.Clock", { "/img/clock.png" }, ClockView::class)
		repository.register(KEYBOARD, "library.element.Keyboard", { "/img/keyboard.png" }, KeyboardView::class)
		repository.register(TERMINAL, "library.element.Terminal", { "/img/terminal.png" }, TerminalView::class)
		repository.register(VIDEO_RAM, "library.element.VideoRam", { "/img/videoram.png" }, VideoRamView::class)
		repository.register(OUTPUT, "library.element.GraphOutput", { "/img/output.png" }, HelpId(DigitalCircuitInOutView::class.simpleName!!)) {
			DigitalCircuitInOutView(model = DigitalCircuitInOutImpl(name = "O", portType = PortType.OUTPUT))
		}
		repository.register(OUTPUT_INPUT, "library.element.GraphInOut", { "/img/inout.png" }, HelpId(DigitalCircuitInOutView::class.simpleName!!)) {
			val inoutView = DigitalCircuitInOutView(model = DigitalCircuitInOutImpl(portType = PortType.INOUT))
			inoutView.orientation = Direction.EAST
			inoutView
		}
		repository.register(JOYSTICK, "library.element.Joystick", { "/img/joystick.png" }, JoystickView::class)
		repository.register(REAL_SWITCH, "library.element.RealSwitch", { "/img/real-switch.png" }, RealSwitchView::class)
		repository.register(DOUBLE_THROW_SWITCH, "library.element.DoubleThrowSwitch", { "/img/double-throw-switch.png" }, DoubleThrowSwitchView::class)

		repository.register(LED, "library.element.LED", { "/img/led.png" }, LEDView::class)
		repository.register(RGB_LED, "library.element.RgbLED", { "/img/rgb-led.png" }, RgbLEDView::class)
		repository.register(SEVEN_SEGMENT_DISPLAY, "library.element.SevenSegmentDisplay", { "/img/7segment.png" }, SevenSegmentDisplayView::class)
		repository.register(SIXTEEN_SEGMENT_DISPLAY, "library.element.SixteenSegmentDisplay", { "/img/16segment.png" }, SixteenSegmentDisplayView::class)
		repository.register(LED_MATRIX, "library.element.LEDMatrix", { "/img/led-matrix.png" }, LEDMatrixView::class)
		repository.register(BUZZER, "library.element.Buzzer", { "/img/buzzer.png" }, BuzzerView::class)

		repository.register(ROM, "library.element.ROM", { BaseModule.properties.getString(ROMView.PROP_ICON_PATH) }, ROMView::class)
		repository.register(RAM, "library.element.RAM", { BaseModule.properties.getString(RAMView.PROP_ICON_PATH) }, RAMView::class)
        repository.register(SYNCHRONOUS_RAM, "library.element.SynchronousRAM", { BaseModule.properties.getString(RAMView.PROP_ICON_PATH) }, SynchronousRAMView::class)
        repository.register(ASYNCHRONOUS_RAM, "library.element.AsynchronousRAM", { BaseModule.properties.getString(RAMView.PROP_ICON_PATH) }, AsynchronousRAMView::class)
		repository.register(LUT, "library.element.LookupTable", { "/img/lut.png" }, LookupTableView::class)
        repository.register(REGISTER, Register.BASE_KEY, { "/img/register.png" }, RegisterView::class)
        repository.register(SHIFT_REGISTER, ShiftRegister.BASE_KEY, { "/img/shift-register.png" }, ShiftRegisterView::class)

		repository.register(RANDOM, "library.element.Random", { "/img/random.png" }, RandomView::class)
		repository.register(BIT_EXTENDER, "library.element.BitExtender", { "/img/bitextender.png" }, BitExtenderView::class)
        repository.register(ADDER, "library.element.Adder", { "/img/adder.png" }, AdderView::class)
        repository.register(SUBTRACTOR, "library.element.Subtractor", { "/img/subtractor.png" }, SubtractorView::class)
        repository.register(MULTIPLIER, "library.element.Multiplier", { "/img/multiplier.png" }, MultiplierView::class)
        repository.register(DIVIDER, "library.element.Divider", { "/img/divider.png" }, DividerView::class)
        repository.register(SHIFTER, "library.element.Shifter", { "/img/shifter.png" }, ShifterView::class)
        repository.register(COMPARATOR, "library.element.Comparator", { "/img/comparator.png" }, ComparatorView::class)
        repository.register(NEGATOR, "library.element.Negator", { "/img/negator.png" }, NegatorView::class)
		repository.register(COUNTER, "library.element.Counter", { "/img/counter.png" }, CounterView::class)

		repository.register(SR_FLIP_FLOP, SRFlipFlop.BASE_KEY, { "/img/sr-flipflop.png" }, SRFlipFlopView::class)
		repository.register(D_FLIP_FLOP, DFlipFlop.BASE_KEY, { "/img/d-flipflop.png" }, DFlipFlopView::class)
		repository.register(JK_FLIP_FLOP, JKFlipFlop.BASE_KEY, { "/img/jk-flipflop.png" }, JKFlipFlopView::class)
		repository.register(T_FLIP_FLOP, TFlipFlop.BASE_KEY, { "/img/t-flipflop.png" }, TFlipFlopView::class)

        repository.register(MULTIPLEXER, Multiplexer.BASE_KEY, { "/img/multiplexer.png" }, MultiplexerView::class)
        repository.register(DECODER, Decoder.BASE_KEY, { "/img/decoder.png" }, DecoderView::class)
        repository.register(PRIORITY_ENCODER, PriorityEncoder.BASE_KEY, { "/img/priority-encoder.png" }, PriorityEncoderView::class)
        repository.register(DEMULTIPLEXER, Demultiplexer.BASE_KEY, { "/img/demultiplexer.png" }, DemultiplexerView::class)

		// Analog

		repository.register(LIGHT_BULB, "library.element.LightBulb", { BaseModule.properties.getString(LightBulbView.PROP_ICON_PATH) }, LightBulbView::class)
		repository.register(BATTERY, "library.element.Battery", { "/img/battery.png" }, BatteryView::class)
		repository.register(CAPACITOR, "library.element.Capacitor", { "/img/capacitor.png" }, CapacitorView::class)
		repository.register(
			INDUCTOR,
			"library.element.Inductor",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/inductor-ieee.png",
				SymbolStyle.EUROPEAN to "/img/inductor-iec.png",
				SymbolStyle.VERBOSE to "/img/inductor-iec.png"
			))::evaluate,
			InductorView::class)
		repository.register(CURRENT_SOURCE, "library.element.CurrentSource", { "/img/current-source.png" }, CurrentSourceView::class)
		repository.register(AC_VOLTAGE_SOURCE, "library.element.ACVoltageSource", { "/img/ac-voltage-source.png" }, ACVoltageSourceView::class)
		repository.register(RESISTOR,
			"library.element.Resistor",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/resistor-ansi.png",
				SymbolStyle.EUROPEAN to "/img/resistor-iec.png",
				SymbolStyle.VERBOSE to "/img/and-iec.png"
			))::evaluate,
			ResistorView::class)
		repository.register(
			ANALOG_SWITCH,
			"library.element.AnalogSwitch",
			{ BaseModule.properties.getString(AnalogSwitchView.PROP_ICON_PATH) },
			AnalogSwitchView::class)
		repository.register(
			ANALOG_DOUBLE_THROW_SWITCH,
			"library.element.AnalogDoubleThrowSwitch",
			{ BaseModule.properties.getString(AnalogDoubleThrowSwitchView.PROP_ICON_PATH) },
			AnalogDoubleThrowSwitchView::class)
		repository.register(ANALOG_GROUND, "library.element.AnalogGround", { "/img/signal-ground.png" }, AnalogGroundView::class)
		repository.register(ANALOG_TRANSISTOR_N, "library.element.AnalogTransistor.nType", { "/img/transistor.png" }, HelpId(AbstractTransistorView::class.simpleName!!)) {
			AnalogTransistorView(TransistorType.N)
		}
		repository.register(ANALOG_TRANSISTOR_P, "library.element.AnalogTransistor.pType", { "/img/transistor.png" }, HelpId(AbstractTransistorView::class.simpleName!!)) {
			AnalogTransistorView(TransistorType.P)
		}
		repository.register(ANALOG_INPUT, "library.element.GraphInput", { "/img/input.png" }, HelpId(AnalogCircuitInOutView::class.simpleName!!)) {
			AnalogCircuitInOutView(model = AnalogCircuitInOut(portType = PortType.INPUT))
		}
		repository.register(ANALOG_OUTPUT, "library.element.GraphOutput", { "/img/output.png" }, HelpId(AnalogCircuitInOutView::class.simpleName!!)) {
			AnalogCircuitInOutView(model = AnalogCircuitInOut(portType = PortType.OUTPUT))
		}
		repository.register(ANALOG_POWER, "library.element.AnalogPower", { "/img/power.png" }, AnalogPowerView::class)
		repository.register(
			ANALOG_RELAY,
			"library.element.AnalogRelay",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/relay-ieee.png",
				SymbolStyle.EUROPEAN to "/img/relay-iec.png",
				SymbolStyle.VERBOSE to "/img/and-iec.png"
			))::evaluate,
			AnalogRelayView::class)
		repository.register(
			ANALOG_DIODE,
			"library.element.AnalogDiode",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/diode-ieee.png",
				SymbolStyle.EUROPEAN to "/img/diode-iec.png",
				SymbolStyle.VERBOSE to "/img/diode-iec.png"
			))::evaluate,
			DiodeView::class)
		repository.register(
			ANALOG_LED,
			"library.element.AnalogLED",
			CurrentSymbolStyleToString(mapOf(
				SymbolStyle.AMERICAN to "/img/analog-led-ieee.png",
				SymbolStyle.EUROPEAN to "/img/analog-led-iec.png",
				SymbolStyle.VERBOSE to "/img/analog-led-iec.png"
			))::evaluate,
			AnalogLEDView::class)
		repository.register(OP_AMP, "library.element.OpAmp", { "/img/op-amp.png" }, OpAmpView::class)
	}

	fun fillBaseElementLibrary(library: Library) {
		val fu = LibraryFolder(Translations.getString("library.folder.frequentlyUsed"))
		addLibraryItem(library, BaseLibraryElement(Digital, SWITCH), fu)
		addLibraryItem(library, BaseLibraryElement(Digital, LED), fu)
		addLibraryItem(library, BaseLibraryElement(Digital, INPUT), fu)
		addLibraryItem(library, BaseLibraryElement(Digital, OUTPUT), fu)
		addLibraryItem(library, BaseLibraryElement(Digital, AND), fu)
		addLibraryItem(library, BaseLibraryElement(Digital, OR), fu)
		addLibraryItem(library, BaseLibraryElement(Digital, NOT), fu)
		addLibraryItem(library, fu, library)

		val net = LibraryFolder(Translations.getString("library.folder.net"))
		addLibraryItem(library, BaseLibraryElement(Digital, CONSTANT), net)
		addLibraryItem(library, BaseLibraryElement(Digital, SPLITTER), net)
		addLibraryItem(library, BaseLibraryElement(Digital, CONCENTRATOR), net)
		addLibraryItem(library, BaseLibraryElement(Digital, BIDIRECTIONAL_SPLITTER), net)
		addLibraryItem(library, BaseLibraryElement(Digital, PROBE), net)
		addLibraryItem(library, BaseLibraryElement(Digital, TUNNEL), net)
		addLibraryItem(library, BaseLibraryElement(Digital, BREAK), net)
		addLibraryItem(library, BaseLibraryElement(Digital, PULL_RESISTOR), net)
		addLibraryItem(library, BaseLibraryElement(Digital, TRANSISTOR_P), net)
		addLibraryItem(library, BaseLibraryElement(Digital, TRANSISTOR_N), net)
		addLibraryItem(library, BaseLibraryElement(Digital, GROUND), net)
		addLibraryItem(library, BaseLibraryElement(Digital, POWER), net)
		addLibraryItem(library, BaseLibraryElement(Digital, REAL_SWITCH), net)
		addLibraryItem(library, BaseLibraryElement(Digital, DOUBLE_THROW_SWITCH), net)
		addLibraryItem(library, BaseLibraryElement(Digital, WIRE_TAP), net)
		addLibraryItem(library, net, library)

		val base = LibraryFolder(Translations.getString("library.folder.baseElements"))
		addLibraryItem(library, BaseLibraryElement(Digital, AND), base)
		addLibraryItem(library, BaseLibraryElement(Digital, OR), base)
		addLibraryItem(library, BaseLibraryElement(Digital, NOT), base)
		addLibraryItem(library, BaseLibraryElement(Digital, NAND), base)
		addLibraryItem(library, BaseLibraryElement(Digital, NOR), base)
		addLibraryItem(library, BaseLibraryElement(Digital, XOR), base)
		addLibraryItem(library, BaseLibraryElement(Digital, XNOR), base)
		addLibraryItem(library, BaseLibraryElement(Digital, BUFFER), base)
		addLibraryItem(library, BaseLibraryElement(Digital, TRISTATE_BUFFER), base)
		addLibraryItem(library, BaseLibraryElement(Digital, DELAY), base)
		addLibraryItem(library, base, library)

		val input = LibraryFolder(Translations.getString("library.folder.input"))
		addLibraryItem(library, BaseLibraryElement(Digital, INPUT), input)
		addLibraryItem(library, BaseLibraryElement(Digital, INPUT_OUTPUT), input)
		addLibraryItem(library, BaseLibraryElement(Digital, SWITCH), input)
		addLibraryItem(library, BaseLibraryElement(Digital, DIP_SWITCH), input)
		addLibraryItem(library, BaseLibraryElement(Digital, CLOCK), input)
		addLibraryItem(library, BaseLibraryElement(Digital, KEYBOARD), input)
		addLibraryItem(library, BaseLibraryElement(Digital, JOYSTICK), input)
		addLibraryItem(library, input, library)

		val output = LibraryFolder(Translations.getString("library.folder.output"))
		addLibraryItem(library, BaseLibraryElement(Digital, OUTPUT), output)
		addLibraryItem(library, BaseLibraryElement(Digital, OUTPUT_INPUT), output)
		addLibraryItem(library, BaseLibraryElement(Digital, LED), output)
		addLibraryItem(library, BaseLibraryElement(Digital, RGB_LED), output)
		addLibraryItem(library, BaseLibraryElement(Digital, SEVEN_SEGMENT_DISPLAY), output)
		addLibraryItem(library, BaseLibraryElement(Digital, LED_MATRIX), output)
		addLibraryItem(library, BaseLibraryElement(Digital, TERMINAL), output)
		addLibraryItem(library, BaseLibraryElement(Digital, BUZZER), output)
		addLibraryItem(library, BaseLibraryElement(Digital, VIDEO_RAM), output)
		addLibraryItem(library, output, library)

		val memory = LibraryFolder(Translations.getString("library.folder.memory"))
		addLibraryItem(library, BaseLibraryElement(Digital, ROM), memory)
        addLibraryItem(library, BaseLibraryElement(Digital, SYNCHRONOUS_RAM), memory)
        addLibraryItem(library, BaseLibraryElement(Digital, ASYNCHRONOUS_RAM), memory)
		addLibraryItem(library, BaseLibraryElement(Digital, LUT), memory)
        val deprecatedMemory = LibraryFolder(Translations.getString("library.folder.deprecated"))
        addLibraryItem(library, BaseLibraryElement(Digital, RAM), deprecatedMemory)
        addLibraryItem(library, deprecatedMemory, memory)
		addLibraryItem(library, memory, library)

		val arithmetic = LibraryFolder(Translations.getString("library.folder.arithmetic"))
        addLibraryItem(library, BaseLibraryElement(Digital, ADDER), arithmetic)
        addLibraryItem(library, BaseLibraryElement(Digital, SUBTRACTOR), arithmetic)
        addLibraryItem(library, BaseLibraryElement(Digital, MULTIPLIER), arithmetic)
        addLibraryItem(library, BaseLibraryElement(Digital, DIVIDER), arithmetic)
        addLibraryItem(library, BaseLibraryElement(Digital, SHIFTER), arithmetic)
        addLibraryItem(library, BaseLibraryElement(Digital, COMPARATOR), arithmetic)
        addLibraryItem(library, BaseLibraryElement(Digital, NEGATOR), arithmetic)
		addLibraryItem(library, BaseLibraryElement(Digital, RANDOM), arithmetic)
		addLibraryItem(library, BaseLibraryElement(Digital, BIT_EXTENDER), arithmetic)
		addLibraryItem(library, arithmetic, library)

		val analog = LibraryFolder(Translations.getString("library.folder.analog"))
		addLibraryItem(library, BaseLibraryElement(Analog, LIGHT_BULB), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, BATTERY), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, RESISTOR), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, ANALOG_SWITCH), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, ANALOG_GROUND), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, ANALOG_TRANSISTOR_N), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, ANALOG_TRANSISTOR_P), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, ANALOG_INPUT), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, ANALOG_OUTPUT), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, ANALOG_POWER), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, CURRENT_SOURCE), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, CAPACITOR), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, INDUCTOR), analog)
		addLibraryItem(library, BaseLibraryElement(Analog, ANALOG_RELAY), analog)
	}

	private fun addLibraryItem(library: Library, item: LibraryItem, directory: LibraryDirectory) {
		item.bindTo(library)
		directory.add(item)
	}

	private fun registerFigures() {
		FigureRegistry.registerDefaultGeometricalFigures()

		FigureRegistry.registerGroup(Translations.getString("antares.figureGroup.circuitSymbols")).apply {
			register(FigureProvider(AndGateFigure.TYPE) { AndGateFigure() })
			register(FigureProvider(OrGateFigure.TYPE) { OrGateFigure() })
			register(FigureProvider(XorGateFigure.TYPE) { XorGateFigure() })
			register(FigureProvider(NotGateFigure.TYPE) { NotGateFigure() })
			register(FigureProvider(Translations.getString("antares.figure.multiplexer")) { createMultiplexerFigure() })
			register(FigureProvider(Translations.getString("antares.figure.demultiplexer")) { createDemultiplexerFigure() })
			register(FigureProvider(Translations.getString("antares.figure.alu")) { createAluFigure() })
			register(FigureProvider(Translations.getString("antares.figure.counterControlBlock")) { createCounterControlBlockFigure() })
			register(FigureProvider(DilCase.TYPE) { DilCase() })
		}
	}

	private fun registerHelpSources() {
		val base = "/base-library"
		val analogBase = "/base-library/analog"
		with (HelpSourceRegistry) {
			register(HelpId(ConstantView::class.simpleName!!), HelpSource("$base/constant"))
			register(HelpId(SplitterView::class.simpleName!!), HelpSource("$base/splitter"))
			register(HelpId(ConcentratorView::class.simpleName!!), HelpSource("$base/combiner"))
			register(HelpId(ProbeView::class.simpleName!!), HelpSource("$base/probe"))
			register(HelpId(TunnelView::class.simpleName!!), HelpSource("$base/tunnel"))
			register(HelpId(BreakView::class.simpleName!!), HelpSource("$base/breakpoint"))
			register(HelpId(PullResistorView::class.simpleName!!), HelpSource("$base/pull-resistor"))
			register(HelpId(TransistorView::class.simpleName!!), HelpSource("$base/transistor"))

			register(HelpId(GroundView::class.simpleName!!), HelpSource("$base/ground"))
			register(HelpId(PowerView::class.simpleName!!), HelpSource("$base/power"))
			register(HelpId(BidirectionalSplitterView::class.simpleName!!), HelpSource("$base/bidi-splitter"))
			register(HelpId(WireTapView::class.simpleName!!), HelpSource("$base/wire-tap"))
			register(HelpId(PowerOnResetView::class.simpleName!!), HelpSource("$base/powerOn-reset"))

			register(And.helpId, HelpSource("$base/and"))
			register(Nand.helpId, HelpSource("$base/nand"))
			register(Or.helpId, HelpSource("$base/or"))
			register(Nor.helpId, HelpSource("$base/nor"))
			register(Xor.helpId, HelpSource("$base/xor"))
			register(Xnor.helpId, HelpSource("$base/xnor"))
			register(Not.helpId, HelpSource("$base/not"))
			register(Buffer.helpId, HelpSource("$base/buffer"))

			register(HelpId(TriStateBufferGateView::class.simpleName!!), HelpSource("$base/tristate-buffer"))
			register(HelpId(DelayGateView::class.simpleName!!), HelpSource("$base/delay"))
			register(HelpId(DigitalCircuitInOutView::class.simpleName!!), HelpSource("$base/port"))

			register(HelpId(SwitchView::class.simpleName!!), HelpSource("$base/switch"))
			register(HelpId(DipSwitchView::class.simpleName!!), HelpSource("$base/dip-switch"))
			register(HelpId(ClockView::class.simpleName!!), HelpSource("$base/clock"))
			register(HelpId(KeyboardView::class.simpleName!!), HelpSource("$base/keyboard"))
			register(HelpId(TerminalView::class.simpleName!!), HelpSource("$base/terminal"))
			register(HelpId(VideoRamView::class.simpleName!!), HelpSource("$base/video-ram"))
			register(HelpId(JoystickView::class.simpleName!!), HelpSource("$base/joystick"))
			register(HelpId(RealSwitchView::class.simpleName!!), HelpSource("$base/real-switch"))
			register(HelpId(DoubleThrowSwitchView::class.simpleName!!), HelpSource("$base/double-throw-switch"))

			register(HelpId(LEDView::class.simpleName!!), HelpSource("$base/led"))
			register(HelpId(RgbLEDView::class.simpleName!!), HelpSource("$base/rgb-led"))
			register(HelpId(SevenSegmentDisplayView::class.simpleName!!), HelpSource("$base/7segment"))
			register(HelpId(SixteenSegmentDisplayView::class.simpleName!!), HelpSource("$base/16segment"))
			register(HelpId(LEDMatrixView::class.simpleName!!), HelpSource("$base/led-matrix"))
			register(HelpId(BuzzerView::class.simpleName!!), HelpSource("$base/buzzer"))

			register(HelpId(ROMView::class.simpleName!!), HelpSource("$base/rom"))
			register(HelpId(RAMView::class.simpleName!!), HelpSource("$base/ram"))
            register(HelpId(SynchronousRAMView::class.simpleName!!), HelpSource("$base/synchronous-ram"))
            register(HelpId(AsynchronousRAMView::class.simpleName!!), HelpSource("$base/asynchronous-ram"))
			register(HelpId(LookupTableView::class.simpleName!!), HelpSource("$base/lut"))
			register(HelpId(RegisterView::class.simpleName!!), HelpSource("$base/register"))
            register(HelpId(ShiftRegisterView::class.simpleName!!), HelpSource("$base/shift-register"))
            register(HelpId(AdderView::class.simpleName!!), HelpSource("$base/basic-arithmetic"))
            register(HelpId(SubtractorView::class.simpleName!!), HelpSource("$base/basic-arithmetic"))
            register(HelpId(MultiplierView::class.simpleName!!), HelpSource("$base/basic-arithmetic"))
            register(HelpId(DividerView::class.simpleName!!), HelpSource("$base/basic-arithmetic"))
            register(HelpId(ShifterView::class.simpleName!!), HelpSource("$base/shifter"))
            register(HelpId(ComparatorView::class.simpleName!!), HelpSource("$base/comparator"))
            register(HelpId(NegatorView::class.simpleName!!), HelpSource("$base/negator"))

			register(HelpId(RandomView::class.simpleName!!), HelpSource("$base/random"))
			register(HelpId(BitExtenderView::class.simpleName!!), HelpSource("$base/bit-extender"))
			register(HelpId(BitExtenderView::class.simpleName!!), HelpSource("$base/counter"))

			register(HelpId(SRFlipFlopView::class.simpleName!!), HelpSource("$base/flipflops"))
			register(HelpId(DFlipFlopView::class.simpleName!!), HelpSource("$base/flipflops"))
			register(HelpId(JKFlipFlopView::class.simpleName!!), HelpSource("$base/flipflops"))
			register(HelpId(DFlipFlopView::class.simpleName!!), HelpSource("$base/flipflops"))

			register(HelpId(MultiplexerView::class.simpleName!!), HelpSource("$base/multiplexer"))
            register(HelpId(DecoderView::class.simpleName!!), HelpSource("$base/decoder"))
            register(HelpId(PriorityEncoderView::class.simpleName!!), HelpSource("$base/priority-encoder"))
            register(HelpId(DemultiplexerView::class.simpleName!!), HelpSource("$base/demultiplexer"))

			// Other
			register(Testcase.SCRIPT_HELP_ID, HelpSource("/circuits/circuit-tests"))
			register(io.antarescircuit.antares.model.addressable.ROM.DISASSEMBLER_HELP_ID, HelpSource("$base/rom#disassembler"))

			// Analog components
			register(HelpId(BatteryView::class.simpleName!!), HelpSource("$analogBase/battery"))
			register(HelpId(CapacitorView::class.simpleName!!), HelpSource("$analogBase/capacitor"))
			register(HelpId(CurrentSourceView::class.simpleName!!), HelpSource("$analogBase/current-source"))
			register(HelpId(DiodeView::class.simpleName!!), HelpSource("$analogBase/diode"))
			register(HelpId(AnalogLEDView::class.simpleName!!), HelpSource("$analogBase/LED"))
			register(HelpId(AnalogDoubleThrowSwitchView::class.simpleName!!), HelpSource("$analogBase/double-throw-switch"))
			register(HelpId(InductorView::class.simpleName!!), HelpSource("$analogBase/inductor"))
			register(HelpId(AnalogCircuitInOutView::class.simpleName!!), HelpSource("$analogBase/inout"))
			register(HelpId(LightBulbView::class.simpleName!!), HelpSource("$analogBase/light-bulb"))
			register(HelpId(AbstractTransistorView::class.simpleName!!), HelpSource("$analogBase/mosfet"))
			register(HelpId(AnalogPowerView::class.simpleName!!), HelpSource("$analogBase/power"))
			register(HelpId(AnalogRelayView::class.simpleName!!), HelpSource("$analogBase/relay"))
			register(HelpId(ResistorView::class.simpleName!!), HelpSource("$analogBase/resistor"))
			register(HelpId(AnalogGroundView::class.simpleName!!), HelpSource("$analogBase/signal-ground"))
			register(HelpId(AnalogSwitchView::class.simpleName!!), HelpSource("$analogBase/switch"))
			register(HelpId(ACVoltageSourceView::class.simpleName!!), HelpSource("$analogBase/ac-voltage-source"))
			register(HelpId(OpAmpView::class.simpleName!!), HelpSource("$analogBase/op-amp"))
		}
	}
}
