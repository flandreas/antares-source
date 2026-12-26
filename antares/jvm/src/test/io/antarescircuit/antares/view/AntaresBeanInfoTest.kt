package io.antarescircuit.antares.view

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.AntaresJvmTestRule
import io.antarescircuit.antares.model.DigitalGraph
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.net.DigitalNet
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.addressable.RAMView
import io.antarescircuit.antares.view.addressable.RAMViewBeanInfo
import io.antarescircuit.antares.view.addressable.AsynchronousRAMView
import io.antarescircuit.antares.view.addressable.AsynchronousRAMViewBeanInfo
import io.antarescircuit.antares.view.addressable.SynchronousRAMView
import io.antarescircuit.antares.view.addressable.SynchronousRAMViewBeanInfo
import io.antarescircuit.antares.view.addressable.ROMView
import io.antarescircuit.antares.view.addressable.ROMViewBeanInfo
import io.antarescircuit.antares.view.app.AntaresGraphViewService
import io.antarescircuit.antares.view.arithmetic.CounterView
import io.antarescircuit.antares.view.arithmetic.CounterViewBeanInfo
import io.antarescircuit.antares.view.arithmetic.RandomView
import io.antarescircuit.antares.view.arithmetic.RandomViewBeanInfo
import io.antarescircuit.antares.view.gate.*
import io.antarescircuit.antares.view.inout.DigitalCircuitInOutView
import io.antarescircuit.antares.view.inout.DigitalCircuitInOutViewBeanInfo
import io.antarescircuit.antares.view.input.*
import io.antarescircuit.antares.view.net.*
import io.antarescircuit.antares.view.net.tunnel.TunnelView
import io.antarescircuit.antares.view.net.tunnel.TunnelViewBeanInfo
import io.antarescircuit.antares.view.output.*
import io.antarescircuit.antares.view.codec.DecoderView
import io.antarescircuit.antares.view.codec.PriorityEncoderView
import io.antarescircuit.antares.view.codec.DecoderViewBeanInfo
import io.antarescircuit.antares.view.codec.PriorityEncoderViewBeanInfo
import io.antarescircuit.antares.view.plexer.DemultiplexerView
import io.antarescircuit.antares.view.plexer.DemultiplexerViewBeanInfo
import io.antarescircuit.antares.view.plexer.MultiplexerView
import io.antarescircuit.antares.view.plexer.MultiplexerViewBeanInfo
import io.antarescircuit.jabbah.base.collection.toImmutableList
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.edit.*
import io.antarescircuit.jabbah.edit.module.EditModule
import io.antarescircuit.jabbah.edit.module.EditModuleUiJvm
import io.antarescircuit.jabbah.edit.properties.AbstractBeanInfo
import io.antarescircuit.jabbah.edit.properties.AbstractReflectionPropertySwing
import io.antarescircuit.jabbah.edit.properties.CommandPropertySwing
import io.antarescircuit.jabbah.graph.view.GraphElementView
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.vertice.VerticeLabelPosition
import io.antarescircuit.jabbah.graph.view.graph.GraphViewImpl
import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.matcher.any
import dev.mokkery.matcher.capture.Capture
import dev.mokkery.matcher.capture.capture
import dev.mokkery.matcher.capture.get
import dev.mokkery.mock
import io.antarescircuit.view.arithmetic.AdderView
import io.antarescircuit.view.arithmetic.AdderViewBeanInfo
import io.antarescircuit.view.arithmetic.SubtractorView
import io.antarescircuit.view.arithmetic.SubtractorViewBeanInfo
import io.antarescircuit.view.arithmetic.DividerView
import io.antarescircuit.view.arithmetic.DividerViewBeanInfo
import io.antarescircuit.view.arithmetic.MultiplierView
import io.antarescircuit.view.arithmetic.MultiplierViewBeanInfo
import io.antarescircuit.view.arithmetic.ComparatorView
import io.antarescircuit.view.arithmetic.ComparatorViewBeanInfo
import io.antarescircuit.view.arithmetic.NegatorView
import io.antarescircuit.view.arithmetic.NegatorViewBeanInfo
import io.antarescircuit.view.arithmetic.ShifterView
import io.antarescircuit.view.arithmetic.ShifterViewBeanInfo
import org.junit.Test
import javax.swing.JComboBox
import kotlin.test.Ignore
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class AntaresBeanInfoTest {

	private val graph: DigitalGraph
	private val drawing = mock<GraphView>(MockMode.autofill)
	private val commandManager = mock<CommandManager>(MockMode.autofill)
	private val viewBuilder: DrawingViewMockBuilder
	private val editor = mock<Editor>(MockMode.autofill)

	init {
		AntaresJvmTestRule.configure()
		EditModule.drawingAppService = AntaresGraphViewService()

		graph = DigitalGraph()
		viewBuilder = DrawingViewMockBuilder().withDrawing(drawing)

		every { drawing.graph } returns graph
		every { drawing.getDrawables(any()) } returns emptyList<GraphElementView<*>>().toImmutableList()
		every { editor.view } returns viewBuilder.build()
		every { editor.active } returns true
		@Suppress("UNCHECKED_CAST")
		every { editor.drawing } returns drawing as Drawing<Component>
		every { editor.commandManager } returns commandManager

		val command = Capture.slot<Command>()
		every { commandManager.beginTransaction(capture(command)) } calls {
			command.get().execute()
		}
	}

	private fun <T: GraphElementView<*>> readWrite(component: T, beanInfo: AbstractBeanInfo<T>) {
		every { drawing.getWithId(any()) } returns component
		every { drawing.getWidthIds(any()) } returns listOf(component)

		val properties = beanInfo.getProperties(component, editor)

		properties
			.forEach { it.readFromObject(component) }

		properties
			.filter { it.isEditable }
			.forEach {
				if (it is CommandPropertySwing<*>) {
					it.forceWriteToObject()
				} else {
					it.writeToObject(component)
				}
			}
	}

    @Test
    fun shouldKeepDecoderSelectPropertiesVisibleWhileConnected() {
        val view = DecoderView()
        try {
            val info = DecoderViewBeanInfo()
            val net = DigitalNet()
            val port = view.model.selectPorts.first()
            net.connect(port)
            val connected = info.getProperties(view, editor)
            for (name in listOf("selectorBitsCount", "combineSelectBits")) {
                assertEquals(false, connected.single { it.name == name }.isEditable)
            }
            assertEquals(true, connected.single { it.name == "useEnablePort" }.isEditable)
            assertEquals(0, connected.count { it.name in listOf("enableDirection", "enableLogic", "triStateOutputs") })

            net.unconnect(port)
            val disconnected = info.getProperties(view, editor)
            for (name in listOf("selectorBitsCount", "combineSelectBits")) {
                assertEquals(true, disconnected.single { it.name == name }.isEditable)
            }
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldExposePriorityEncoderSettingsAndLimitInputWidth() {
        val view = PriorityEncoderView()
        try {
            view.useEnablePort = true
            val info = PriorityEncoderViewBeanInfo()
            readWrite(view, info)
            val properties = info.getProperties(view, editor)
            @Suppress("UNCHECKED_CAST")
            val input = properties.single { it.name == "inputBitsCount" } as CommandPropertySwing<PortCount>
            assertEquals((1..16).toList(), PortCount.entries.filter(input.filter).map { it.count })
            val direction = properties.single { it.name == "enableDirection" }
            val combo = EditModuleUiJvm.propertyEditorRegistry.getEditor(direction).customEditor as JComboBox<*>
            assertEquals(listOf(Direction.NORTH, Direction.SOUTH), (0 until combo.itemCount).map { combo.getItemAt(it) })
            for (name in listOf("combineInputBits", "enableLogic")) {
                assertEquals(1, properties.count { it.name == name })
            }
            val net = DigitalNet()
            net.connect(view.model.enable)
            assertEquals(false, info.getProperties(view, editor).single { it.name == "useEnablePort" }.isEditable)
            net.unconnect(view.model.enable)
            view.useEnablePort = false
            val hidden = info.getProperties(view, editor)
            assertEquals(true, hidden.single { it.name == "useEnablePort" }.isEditable)
            assertEquals(0, hidden.count { it.name == "enableDirection" || it.name == "enableLogic" })
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldExposeDecoderSettingsAndLimitSelectWidth() {
        val view = DecoderView()
        try {
            view.useEnablePort = true
            val info = DecoderViewBeanInfo()
            readWrite(view, info)
            val properties = info.getProperties(view, editor)
            @Suppress("UNCHECKED_CAST")
            val selector = properties.single { it.name == "selectorBitsCount" } as CommandPropertySwing<PortCount>
            assertEquals((1..6).toList(), PortCount.entries.filter(selector.filter).map { it.count })
            val direction = properties.single { it.name == "enableDirection" }
            val combo = EditModuleUiJvm.propertyEditorRegistry.getEditor(direction).customEditor as JComboBox<*>
            assertEquals(listOf(Direction.NORTH, Direction.SOUTH), (0 until combo.itemCount).map { combo.getItemAt(it) })
            for (name in listOf("combineSelectBits", "useEnablePort", "enableLogic", "triStateOutputs")) {
                assertEquals(1, properties.count { it.name == name })
            }
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldExposeDemultiplexerPropertiesAndHideUnusedEnableLogic() {
        val view = DemultiplexerView()
        try {
            val info = DemultiplexerViewBeanInfo()
            readWrite(view, info)
            val properties = info.getProperties(view, editor)
            @Suppress("UNCHECKED_CAST")
            val selector = properties.single { it.name == "selectorBitsCount" } as CommandPropertySwing<PortCount>
            assertEquals((1..6).toList(), PortCount.entries.filter(selector.filter).map { it.count })
            assertEquals(1, properties.count { it.name == "enableLogic" })
            view.useEnablePort = false
            assertEquals(0, info.getProperties(view, editor).count { it.name == "enableLogic" })
            assertEquals(false, view.getPortView(view.model.enable)!!.visible)
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldOfferOneToSixMultiplexerSelectorBits() {
        val view = MultiplexerView()
        try {
            @Suppress("UNCHECKED_CAST")
            val property = MultiplexerViewBeanInfo().getProperties(view, editor)
                .single { it.name == "selectorBitsCount" } as CommandPropertySwing<PortCount>
            assertEquals((1..6).toList(), PortCount.entries.filter(property.filter).map { it.count })
        } finally {
            view.dispose()
        }
    }

	// arithmetic

    @Test
    fun shouldAllowConnectedWidthChangesAndReportMismatchesUntilWidthsAgree() {
        val adder = AdderView()
        val subtractor = SubtractorView()
        val comparator = ComparatorView()
        val negator = NegatorView()
        try {
            val a = DigitalNet()
            a.connect(adder.model.sum)
            a.connect(comparator.model.inputA)
            a.connect(negator.model.input)
            DigitalNet().connect(negator.model.output)
            val b = DigitalNet()
            b.connect(subtractor.model.difference)
            b.connect(comparator.model.inputB)
            DigitalNet().connect(comparator.model.outputEqual)

            fun <T : GraphElementView<*>> editable(view: T, info: AbstractBeanInfo<T>, name: String): Boolean {
                val property = info.getProperties(view, editor).single { it.name == name }
                return (property as AbstractReflectionPropertySwing<*>).editable
            }
            assertEquals(true, editable(negator, NegatorViewBeanInfo(), "bitWidth"))
            assertEquals(true, editable(adder, AdderViewBeanInfo(), "bitWidth"))
            assertEquals(true, editable(subtractor, SubtractorViewBeanInfo(), "bitWidth"))
            assertEquals(true, editable(comparator, ComparatorViewBeanInfo(), "bitWidth"))
            assertEquals(true, editable(comparator, ComparatorViewBeanInfo(), "signedOperation"))

            assertNull(a.designError)
            assertNull(b.designError)
            fun pinLayout() = comparator.getPortViews().map { Triple(it.port, it.location, it.visible) }
            val originalLayout = pinLayout()
            comparator.bitWidth = BitWidth.BW_16
            assertNotNull(a.designError)
            assertNotNull(b.designError)
            assertSame(a, comparator.model.inputA.net)
            assertSame(b, comparator.model.inputB.net)
            assertEquals(originalLayout, pinLayout())
            assertEquals(BitWidth.BW_1, comparator.model.outputEqual.bitWidth)

            adder.bitWidth = BitWidth.BW_16
            assertNotNull(a.designError)
            negator.bitWidth = BitWidth.BW_16
            assertEquals(BitWidth.BW_16, negator.model.output.bitWidth)
            assertNull(a.designError)
            assertNotNull(b.designError)
            subtractor.bitWidth = BitWidth.BW_16
            assertNull(b.designError)
        } finally {
            negator.dispose()
            comparator.dispose()
            subtractor.dispose()
            adder.dispose()
        }
    }

    @Test
    fun shouldOfferFixedDirectionOnlyWithoutDirectionPin() {
        val view = ShifterView()
        try {
            val info = ShifterViewBeanInfo()
            assertEquals(true, info.getProperties(view, editor).any { it.name == "shiftDirection" })
            view.dynamicShiftDirection = true
            DigitalNet().connect(view.model.directionInput)
            val properties = info.getProperties(view, editor)
            assertEquals(false, properties.any { it.name == "shiftDirection" })
            fun editable(name: String) =
                (properties.single { it.name == name } as AbstractReflectionPropertySwing<*>).editable
            assertEquals(true, editable("bitWidth"))
            assertEquals(false, editable("dynamicShiftDirection"))
            assertEquals(true, editable("mode"))
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldKeepConnectedDividerPinsVisibleAndAllowWidthChanges() {
        val view = DividerView()
        try {
            view.useHighDividend = true
            DigitalNet().connect(view.model.highDividend)
            val properties = DividerViewBeanInfo().getProperties(view, editor)
            fun editable(name: String) =
                (properties.single { it.name == name } as AbstractReflectionPropertySwing<*>).editable
            assertEquals(true, editable("bitWidth"))
            assertEquals(false, editable("useHighDividend"))
            assertEquals(true, editable("signedOperation"))
        } finally {
            view.dispose()
        }
    }

    @Test
    fun shouldLockOnlyMultiplierOptionsThatAffectConnectedPins() {
        val view = MultiplierView()
        try {
            val info = MultiplierViewBeanInfo()
            fun editable(name: String): Boolean {
                val property = info.getProperties(view, editor).single { it.name == name }
                return (property as AbstractReflectionPropertySwing<*>).editable
            }
            view.useCarryIn = true
            DigitalNet().connect(view.model.carryIn)
            assertEquals(true, editable("bitWidth"))
            assertEquals(false, editable("useCarryIn"))
            assertEquals(true, editable("splitProduct"))
            DigitalNet().connect(view.model.product)
            assertEquals(false, editable("splitProduct"))
            assertEquals(true, editable("signedOperation"))
        } finally {
            view.dispose()
        }
    }

	@Test
	fun shouldAllowChangingCounterDataPropertiesWithControlConnections() {
		val view = CounterView()
		try {
			assertCounterDataPropertiesEditable(view, true)
			for (port in listOf(
				view.model.clockInput,
				view.model.enableInput,
				view.model.enableOutput,
				view.model.upDownInput,
				view.model.loadCountInput,
				view.model.resetInput,
				view.model.carryOutOutput,
			)) {
				DigitalNet().connect(port)
				assertCounterDataPropertiesEditable(view, true)
			}
		} finally {
			view.dispose()
		}
	}

	@Test
	fun shouldDisableCounterDataPropertiesWhenAnyDataPortIsConnected() {
		val view = CounterView()
		try {
			for (index in 0 until view.branchCount.count) {
				for (port in listOf(view.model.getDataInput(index), view.model.getDataOutput(index))) {
					val net = DigitalNet()
					net.connect(port)
					assertCounterDataPropertiesEditable(view, false)
					net.unconnect(port)
					assertCounterDataPropertiesEditable(view, true)
				}
			}
		} finally {
			view.dispose()
		}
	}

	private fun assertCounterDataPropertiesEditable(view: CounterView, editable: Boolean) {
		val properties = CounterViewBeanInfo().getProperties(view, editor)
		for (name in listOf("bitWidth", "branchCount")) {
			val property = properties.single { it.name == name } as AbstractReflectionPropertySwing<*>
			assertEquals(editable, property.editable, name)
		}
	}

	@Test
	fun shouldEditCounterEnableLogicPropertiesIndependently() {
		val view = CounterView()
		try {
			readWrite(view, CounterViewBeanInfo())
			val properties = CounterViewBeanInfo().getProperties(view, editor)
			for (name in listOf("enableInputLogic", "enableOutputLogic")) {
				val property = properties.single { it.name == name }
				property.readFromObject(view)
				assertEquals(Logic.NEGATIVE, property.value)
				property.value = Logic.POSITIVE
				property.writeToObject(view)
			}
			assertEquals(Logic.POSITIVE, view.model.enableInputLogic)
			assertEquals(Logic.POSITIVE, view.model.enableOutputLogic)
		} finally {
			view.dispose()
		}
	}

	@Test
	fun shouldEditCounterMasterSlaveBeanProperty() {
		val view = CounterView()
		try {
			readWrite(view, CounterViewBeanInfo())
			val property = CounterViewBeanInfo().getProperties(view, editor).single { it.name == "masterSlave" }
			property.readFromObject(view)
			assertEquals(false, property.value)
			property.value = true
			property.writeToObject(view)
			assertEquals(true, view.model.masterSlave)
			property.value = false
			property.writeToObject(view)
			assertEquals(false, view.model.masterSlave)
		} finally {
			view.dispose()
		}
	}

	@Test
	fun shouldReadWriteRandomView() {
		readWrite(RandomView(), RandomViewBeanInfo())
	}

	// gate

	@Test
	fun shouldReadWriteAndGateView() {
		readWrite(LogicGateView.andGateView(), LogicGateViewBeanInfo())
	}

	@Test
	fun shouldReadWriteBufferGateView() {
		readWrite(LogicGateView.bufferGateView(), LogicGateViewBeanInfo())
	}

	@Test
	fun shouldDelayGateView() {
		readWrite(DelayGateView(), DelayGateViewBeanInfo())
	}

	@Test
	fun shouldReadWriteNandGateView() {
		readWrite(LogicGateView.nandGateView(), LogicGateViewBeanInfo())
	}

	@Test
	fun shouldReadWriteNorGateView() {
		readWrite(LogicGateView.norGateView(), LogicGateViewBeanInfo())
	}

	@Test
	fun shouldReadWriteNotGateView() {
		readWrite(LogicGateView.notGateView(), LogicGateViewBeanInfo())
	}

	@Test
	fun shouldReadWriteOrGateView() {
		readWrite(LogicGateView.orGateView(), LogicGateViewBeanInfo())
	}

	@Test
	fun shouldReadWriteTriStateBufferGateView() {
		readWrite(TriStateBufferGateView(), TriStateBufferGateViewBeanInfo())
	}

	@Test
	fun shouldReadWriteXnorGateView() {
		readWrite(LogicGateView.xnorGateView(), LogicGateViewBeanInfo())
	}

	@Test
	fun shouldReadWriteXorGateView() {
		readWrite(LogicGateView.xorGateView(), LogicGateViewBeanInfo())
	}

	// inout

	@Test
	@Ignore
	fun shouldReadWriteCircuitInOutView() {
		readWrite(DigitalCircuitInOutView(), DigitalCircuitInOutViewBeanInfo())
	}

	// input

	@Test
	fun shouldReadWriteClockView() {
		readWrite(ClockView(), ClockViewBeanInfo())
	}

	@Test
	fun shouldReadWriteDipSwitchView() {
		readWrite(DipSwitchView(), DipSwitchViewBeanInfo())
	}

	@Test
	fun shouldReadWriteKeyboardView() {
		readWrite(KeyboardView(), KeyboardViewBeanInfo())
	}

	@Test
	fun shouldReadWriteSwitchView() {
        val view = SwitchView()
        val info = SwitchViewBeanInfo()
        for (position in VerticeLabelPosition.entries) {
            view.labelPosition = position
            readWrite(view, info)
            val names = info.getProperties(view, editor).map { it.name }
            assertEquals(position == VerticeLabelPosition.INTERNAL, "buttonWidth" in names)
        }
	}

	// memory

	@Test
	fun shouldReadWriteROMView() {
		readWrite(ROMView(), ROMViewBeanInfo())
	}

	@Test
	fun shouldReadWriteRAMView() {
		readWrite(RAMView(), RAMViewBeanInfo())
	}

    @Test
    fun shouldReadWriteSynchronousRAMView() {
        readWrite(SynchronousRAMView(), SynchronousRAMViewBeanInfo())
    }

    @Test
    fun shouldReadWriteAsynchronousRAMView() {
        readWrite(AsynchronousRAMView(), AsynchronousRAMViewBeanInfo())
    }

	// net

	@Test
	fun shouldReadWriteConcentratorView() {
		readWrite(ConcentratorView(), ConcentratorViewBeanInfo())
	}

	@Test
	fun shouldReadWriteConstantView() {
		readWrite(ConstantView(), ConstantViewBeanInfo())
	}

	@Test
	fun shouldReadWriteDigitalEdgeView() {
		val graphView = GraphViewImpl()
		val component = DigitalEdgeView()
		graphView.add(component)
		readWrite(component, DigitalEdgeViewBeanInfo())
	}

	@Test
	fun shouldReadWriteProbeView() {
		readWrite(ProbeView(), ProbeViewBeanInfo())
	}

	@Test
	fun shouldReadWriteSplitterView() {
		readWrite(SplitterView(), SplitterViewBeanInfo())
	}

	@Test
	fun shouldReadWriteTunnelView() {
		readWrite(TunnelView(), TunnelViewBeanInfo())
	}

	@Test
	fun shouldReadWriteBreakView() {
		readWrite(BreakView(), BreakViewBeanInfo())
	}

	// output

	@Test
	fun shouldReadWriteLEDMatrixView() {
		readWrite(LEDMatrixView(), LEDMatrixViewBeanInfo())
	}

    @Test
    fun shouldOfferIlluminationAndSecrecyOnlyOnAnnunciators() {
        val view = LEDView()
        val info = LEDViewBeanInfo()
        for (shape in LEDShape.entries) {
            view.ledShape = shape
            readWrite(view, info)
            val names = info.getProperties(view, editor).map { it.name }
            assertEquals(shape == LEDShape.AnnunciatorLight, "annunciatorWidth" in names)
            assertEquals(shape == LEDShape.AnnunciatorLight, "illumination" in names)
            assertEquals(shape == LEDShape.AnnunciatorLight, "secretUntilLit" in names)
            assertEquals(shape != LEDShape.AnnunciatorLight, "showExternalLabel" in names)
        }
    }

	@Test
	fun shouldReadWriteLEDView() {
		readWrite(LEDView(), LEDViewBeanInfo())
	}

	@Test
	fun shouldReadWriteRgbLEDView() {
		readWrite(RgbLEDView(), RgbLEDViewBeanInfo())
	}

	@Test
	fun shouldReadWriteSevenSegmentDisplayView() {
		readWrite(SevenSegmentDisplayView(), SevenSegmentDisplayViewBeanInfo())
	}

	@Test
	fun shouldReadWriteTerminalView() {
		readWrite(TerminalView(), TerminalViewBeanInfo())
	}
}
