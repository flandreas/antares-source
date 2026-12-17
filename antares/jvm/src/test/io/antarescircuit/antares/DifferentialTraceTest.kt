package io.antarescircuit.antares

import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.gate.CurrentUndefinedGateInputBehavior
import io.antarescircuit.antares.model.gate.NonUnaryLogicGate
import io.antarescircuit.antares.model.gate.NonUnaryLogicGateType
import io.antarescircuit.antares.model.gate.TriStateBufferGate
import io.antarescircuit.antares.model.gate.UnaryLogicGate
import io.antarescircuit.antares.model.gate.UnaryLogicGateType
import io.antarescircuit.antares.model.gate.UndefinedGateInputBehavior
import io.antarescircuit.antares.model.input.AbstractSwitch
import io.antarescircuit.antares.model.input.Clock
import io.antarescircuit.antares.model.net.DigitalCombinedNetAccess
import io.antarescircuit.antares.model.net.Probe
import io.antarescircuit.antares.model.port.DigitalPortImpl
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.BitWidthExpression
import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.antares.view.theme.AntaresThemes
import io.antarescircuit.jabbah.app.AbstractDesktopApplication
import io.antarescircuit.jabbah.app.CurrentApplicationVersion
import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.event.EventBusImpl
import io.antarescircuit.jabbah.base.math.MILLION
import io.antarescircuit.jabbah.base.time.ControlledTimeService
import io.antarescircuit.jabbah.base.time.ControlledTimer
import io.antarescircuit.jabbah.base.time.SystemSpeed
import io.antarescircuit.jabbah.base.time.TimeService
import io.antarescircuit.jabbah.draw.graphics.CompositeColor
import io.antarescircuit.jabbah.edit.DrawingViewMockBuilder
import io.antarescircuit.jabbah.edit.properties.magnitude.Magnitude
import io.antarescircuit.jabbah.edit.properties.magnitude.MagnitudeValue
import io.antarescircuit.jabbah.edit.properties.magnitude.SIUnit
import io.antarescircuit.jabbah.execution.ForwardSignalHandler
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.execution.actor.Actor
import io.antarescircuit.jabbah.execution.actor.ActorData
import io.antarescircuit.jabbah.execution.actor.ActorImpl
import io.antarescircuit.jabbah.execution.actor.ActorListener
import io.antarescircuit.jabbah.execution.issue.IssueCollector
import io.antarescircuit.jabbah.execution.noise.NoNoiseGenerator
import io.antarescircuit.jabbah.execution.noise.NoiseGeneratorHolder
import io.antarescircuit.jabbah.execution.scheduler.ManualSchedulerTask
import io.antarescircuit.jabbah.execution.scheduler.SchedulerImpl
import io.antarescircuit.jabbah.execution.scheduler.TimedSchedulerTask
import io.antarescircuit.jabbah.execution.speed.CurrentSystemSpeedCategory
import io.antarescircuit.jabbah.graph.GraphApplicationContextHolder
import io.antarescircuit.jabbah.graph.library.FileLibraryPersistenceService
import io.antarescircuit.jabbah.graph.library.LibraryIdentification
import io.antarescircuit.jabbah.graph.library.LibraryManagementService
import io.antarescircuit.jabbah.graph.library.LibraryModule
import io.antarescircuit.jabbah.graph.library.ResourceLibraryPersistenceService
import io.antarescircuit.jabbah.graph.library.dictionary.FileLibraryDictionaryPersistenceService
import io.antarescircuit.jabbah.graph.library.dictionary.LibraryDictionaryService
import io.antarescircuit.jabbah.graph.library.dictionary.ResourceLibraryDictionaryPersistenceService
import io.antarescircuit.jabbah.graph.model.Graph
import io.antarescircuit.jabbah.graph.model.GraphElementEvent
import io.antarescircuit.jabbah.graph.model.GraphElementListener
import io.antarescircuit.jabbah.graph.model.IgnoredSimulationEvents
import io.antarescircuit.jabbah.graph.model.InputPort
import io.antarescircuit.jabbah.graph.model.Net
import io.antarescircuit.jabbah.graph.model.OutputPort
import io.antarescircuit.jabbah.graph.model.SampledGraphActorData
import io.antarescircuit.jabbah.graph.model.Vertice
import io.antarescircuit.jabbah.graph.model.module.GraphModelModule
import io.antarescircuit.jabbah.graph.model.nonvolatile.NonVolatileServiceJvm
import io.antarescircuit.jabbah.graph.model.port.PortImpl
import io.antarescircuit.jabbah.graph.model.vertice.SubGraphVerticeRef
import io.antarescircuit.jabbah.graph.project.ProjectManagementService
import io.antarescircuit.jabbah.graph.project.ProjectModule
import io.antarescircuit.jabbah.graph.ui.GraphViewUI
import io.antarescircuit.jabbah.graph.view.GraphView
import io.antarescircuit.jabbah.graph.view.GraphViewExecutionController
import java.io.BufferedWriter
import java.io.File
import java.io.StringWriter
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Deterministic differential trace harness across every circuit in every sample project under
 * `antares/samples/projects/`, plus scripted interaction, theme-switch formatting, and edge cases.
 *
 * When `ANTARES_TRACE_OUT` is set in the environment, writes the full canonical trace to that path
 * so two checkouts (base vs branch) can be diffed byte-for-byte.
 */
class DifferentialTraceTest {

	companion object {
		private const val SIM_DURATION_NS = 5_000_000L // 5 ms simulated time
		private const val MAX_STEPS_PER_CIRCUIT = 20_000
		private const val INTERACTION_STEP_NS = 2_000_000L // 2 ms per scripted interaction phase
		private const val INTERACTION_MAX_STEPS = 10_000

		private val INTERACTIVE_PROJECTS = setOf(
			"00b0c75e-a466-45ae-b2e8-e18817f69eea", // Bidirectional Splitter
			"0ed52eed-2665-4fe1-81c9-d91d2a7e7971", // Hexadecimal Keyboard
			"d10cb564-42c2-4880-baf4-17c507b1526a", // Microcomputer (Tanenbaum)
			"99ca287b-124d-4e16-9f2e-409bf4a6761d", // Ben Eater 8-bit computer
			"fead04a7-e807-4eec-bc8b-fcf8d7b47eab", // Logic Gates from transistors
		)
	}

	private data class TraceStats(
		var projects: Int = 0,
		var circuits: Int = 0,
		var interactionRuns: Int = 0,
		var signalEvents: Int = 0,
		var issueEvents: Int = 0,
	)

	@Test
	fun generateCanonicalDifferentialTrace() {
		configureSampleEnvironment()

		val outPath = System.getenv("ANTARES_TRACE_OUT")
		val stats = TraceStats()

		val writer: BufferedWriter = if (!outPath.isNullOrBlank()) {
			val file = File(outPath)
			file.parentFile?.mkdirs()
			file.bufferedWriter(Charsets.UTF_8)
		} else {
			BufferedWriter(StringWriter())
		}

		writer.use { out ->
			val systemLibrary = LibraryModule.libraryService.loadLibrary(
				LibraryIdentification(LibraryModule.DEF_LIBRARY_UUID, null),
				isSystem = true
			)
			val systemMetaGraphIds = systemLibrary.metaGraphIds.toSet()

			val projectEntries = ProjectModule.projectDictionaryService
				.getEntries()
				.sortedBy { it.uuid.id }

			for (entry in projectEntries) {
				stats.projects++
				LibraryModule.libraryHolder.l = systemLibrary
				ProjectModule.projectManagementService.open(LibraryIdentification(entry.uuid, null))
				val library = LibraryModule.libraryHolder.library
				val circuitIds = library.metaGraphIds
					.filter { it !in systemMetaGraphIds }
					.sortedBy { it.id }

				out.appendLine("=== PROJECT ${entry.uuid.id} (${entry.name.getTranslation()}) circuits=${circuitIds.size} ===")

				for (circuitId in circuitIds) {
					stats.circuits++
					traceCircuit(
						out = out,
						stats = stats,
						projectUuid = entry.uuid.id,
						circuitId = circuitId,
						speed = SystemSpeed.DEFAULT_SPEED,
						toggleSwitches = false,
						label = "sample"
					)

					if (entry.uuid.id in INTERACTIVE_PROJECTS) {
						val metaGraph = library.getMetaGraph(circuitId)
						val hasSwitches = metaGraph.graph.model?.elements?.any { it is AbstractSwitch<*> } == true
						if (hasSwitches) {
							stats.interactionRuns++
							traceCircuit(
								out = out,
								stats = stats,
								projectUuid = entry.uuid.id,
								circuitId = circuitId,
								speed = SystemSpeed.DEFAULT_SPEED,
								toggleSwitches = true,
								label = "interactive_normal"
							)
							stats.interactionRuns++
							traceCircuit(
								out = out,
								stats = stats,
								projectUuid = entry.uuid.id,
								circuitId = circuitId,
								speed = SystemSpeed.MAX_SPEED,
								toggleSwitches = true,
								label = "interactive_max_speed"
							)
						}
					}
				}
			}

			traceClockedComputerRuns(out, stats, systemLibrary)
			traceThemeAndEdgeCases(out)
		}

		println(
			"DIFF_TRACE_SUMMARY projects=${stats.projects} circuits=${stats.circuits} " +
				"interactionRuns=${stats.interactionRuns} signalEvents=${stats.signalEvents} " +
				"issueEvents=${stats.issueEvents}" +
				if (!outPath.isNullOrBlank()) " out=$outPath" else ""
		)
		assertTrue(stats.projects >= 8, "Expected at least 8 sample projects, got ${stats.projects}")
		assertTrue(stats.circuits >= 80, "Expected at least 80 sample circuits, got ${stats.circuits}")
		assertTrue(stats.signalEvents > 10_000, "Expected > 10,000 traced signal events, got ${stats.signalEvents}")
	}

	private fun configureSampleEnvironment() {
		AntaresTestRule.configure()
		CurrentApplicationVersion.codeVersion = AbstractDesktopApplication.readCodeVersion()
		CurrentApplicationVersion.dataVersion = AbstractDesktopApplication.readDataVersion()
		CurrentUndefinedGateInputBehavior.value = UndefinedGateInputBehavior.ReadAs0

		val samplesRoot = Paths.get("samples").toAbsolutePath()
		LibraryModule.DEF_LIBRARY_UUID = AntaresApplication.DEF_LIBRARY_UUID
		LibraryModule.systemLibraryPersistenceService = ResourceLibraryPersistenceService()
		LibraryModule.systemLibraryDictionaryService =
			LibraryDictionaryService(ResourceLibraryDictionaryPersistenceService())
		LibraryModule.libraryManagementService = LibraryManagementService()

		ProjectModule.projectDictionaryService =
			LibraryDictionaryService(FileLibraryDictionaryPersistenceService({ samplesRoot.toString() }, "projects"))
		ProjectModule.projectLibraryPersistenceService =
			FileLibraryPersistenceService({ samplesRoot.toString() }, "projects")
		ProjectModule.projectManagementService = ProjectManagementService()

		GraphModelModule.nonVolatileService = NonVolatileServiceJvm({ samplesRoot.toString() }, "nonVolatile")
	}

	private fun traceCircuit(
		out: BufferedWriter,
		stats: TraceStats,
		projectUuid: String,
		circuitId: UUID,
		speed: Int,
		toggleSwitches: Boolean,
		label: String,
	) {
		CurrentUndefinedGateInputBehavior.value = UndefinedGateInputBehavior.ReadAs0
		val library = LibraryModule.libraryHolder.library
		val metaGraph = library.getMetaGraph(circuitId)
		val graphView: GraphView = metaGraph.graph.graphView
		val graph: Graph = graphView.graph!!

		val eventBus = EventBusImpl()
		val issueCollector = IssueCollector(eventBus = eventBus)
		val currentSystemSpeedCategory = CurrentSystemSpeedCategory(SystemSpeed(speed, eventBus), eventBus)
		val timeService = ControlledTimeService()
		val timer = ControlledTimer(timeService)
		val task = TimedSchedulerTask(CurrentSystemSpeedCategory(SystemSpeed(speed)), timer)
		val scheduler = SchedulerImpl(
			currentSystemSpeedCategory,
			timeService,
			eventBus,
			NoiseGeneratorHolder(NoNoiseGenerator()),
			task = task
		)

		val drawingViewBuilder = DrawingViewMockBuilder().withDrawingAccessor { graphView }
		val graphViewUI = mock<GraphViewUI>(MockMode.autofill)
		every { graphViewUI.drawingView } returns drawingViewBuilder.build()

		val executionController = GraphViewExecutionController(
			graphViewUI = graphViewUI,
			isRoot = true,
			rootGraphProvider = { graphView.graph },
			graphViewsProvider = { listOf(graphView) },
			applicationContextHolder = GraphApplicationContextHolder(scheduler, eventBus),
			eventBus = eventBus,
		)

		val attachedListeners = mutableListOf<Pair<Net<*>, GraphElementListener>>()
		var circuitEvents = 0

		try {
			out.appendLine("--- CIRCUIT [$label] project=$projectUuid circuit=${circuitId.id} name=${metaGraph.name} type=${graph.type.customName} speed=$speed ---")

			// Bind recursively before activation so listeners capture startup events from t=0.
			graph.bind(true, library)
			attachNetListeners(graph, "root", scheduler, out, attachedListeners) {
				circuitEvents++
				stats.signalEvents++
			}

			scheduler.isActive = true
			graphView.checkDesign(scheduler, eventBus)

			var totalSteps = 0
			if (!toggleSwitches) {
				totalSteps += advanceSimulation(timeService, scheduler, SIM_DURATION_NS, MAX_STEPS_PER_CIRCUIT)
			} else {
				var targetTime = INTERACTION_STEP_NS
				totalSteps += advanceSimulation(timeService, scheduler, targetTime, INTERACTION_MAX_STEPS)

				val switches = graph.elements.filterIsInstance<AbstractSwitch<*>>().sortedBy { it.id }
				for (sw in switches.take(3)) {
					out.appendLine("  action t=${scheduler.executionTime} toggle switch id=${sw.id} name=${sw.name} wasOn=${sw.isOn}")
					sw.toggle(scheduler)
					targetTime += INTERACTION_STEP_NS
					totalSteps += advanceSimulation(timeService, scheduler, targetTime, INTERACTION_MAX_STEPS)
				}
				// Toggle first switch back to exercise falling edge / release behavior.
				switches.firstOrNull()?.let { sw ->
					out.appendLine("  action t=${scheduler.executionTime} toggle_back switch id=${sw.id} name=${sw.name} wasOn=${sw.isOn}")
					sw.toggle(scheduler)
					targetTime += INTERACTION_STEP_NS
					totalSteps += advanceSimulation(timeService, scheduler, targetTime, INTERACTION_MAX_STEPS)
				}
			}

			out.appendLine("  summary t=${scheduler.executionTime} steps=$totalSteps events=$circuitEvents remainingSlots=${scheduler.numberOfRemainingSlots}")
			dumpFinalState(graph, "root", out)

			val issues = issueCollector.issues
			stats.issueEvents += issues.size
			for (issue in issues) {
				out.appendLine("  issue severity=${issue.severity} name=${issue.name} origin=${issue.origin} desc=${issue.description}")
			}
		} finally {
			for ((net, listener) in attachedListeners) {
				net.removeGraphElementListener(listener)
			}
			scheduler.isActive = false
			graph.executionStopped(scheduler)
			executionController.dispose()
			scheduler.dispose()
			currentSystemSpeedCategory.dispose()
		}
	}

	private fun advanceSimulation(
		timeService: ControlledTimeService,
		scheduler: SchedulerImpl,
		targetTimeNs: Long,
		maxSteps: Int,
	): Int {
		timeService.setTimeNanos(targetTimeNs)
		var steps = 0
		while (!scheduler.isQueueEmpty && steps < maxSteps && scheduler.executionTime < targetTimeNs) {
			val result = scheduler.execute()
			steps++
			if (!result.recalculated) break
		}
		return steps
	}

	private fun attachNetListeners(
		graph: Graph,
		prefix: String,
		scheduler: SchedulerImpl,
		out: BufferedWriter,
		attached: MutableList<Pair<Net<*>, GraphElementListener>>,
		onEvent: () -> Unit,
	) {
		val nets = graph.elements.filterIsInstance<Net<*>>().sortedBy { it.id }
		for (net in nets) {
			val netPath = "$prefix/n${net.id}"
			val listener = object : GraphElementListener {
				override val ignoredSimulationEvents: Int get() = IgnoredSimulationEvents.NONE
				override fun checkStateChange(e: GraphElementEvent) {}
				override fun stateChanged(e: GraphElementEvent) {
					if (e.reason == Net.STATE_CHANGE_SIGNAL) {
						onEvent()
						out.appendLine(
							"  ev t=${scheduler.executionTime} net=$netPath sig=${formatSignal(net.signal)} err=${net.executionError?.tooltipText}"
						)
					}
				}
			}
			net.addGraphElementListener(listener)
			attached.add(net to listener)
		}
		val vertices = graph.elements.filterIsInstance<Vertice>().sortedBy { it.id }
		for (vertice in vertices) {
			if (vertice is SubGraphVerticeRef && !vertice.hasDesignError) {
				val inner = vertice.getGraphIfNotBroken()
				if (inner != null) {
					attachNetListeners(inner, "$prefix/sg${vertice.id}", scheduler, out, attached, onEvent)
				}
			}
		}
	}

	private fun dumpFinalState(graph: Graph, prefix: String, out: BufferedWriter) {
		for (net in graph.elements.filterIsInstance<Net<*>>().sortedBy { it.id }) {
			out.appendLine("  final_net $prefix/n${net.id} sig=${formatSignal(net.signal)} err=${net.executionError?.tooltipText}")
		}
		for (vertice in graph.elements.filterIsInstance<Vertice>().sortedBy { it.id }) {
			if (vertice is Probe) {
				val sig = vertice.getPort<DigitalSignal>(1).let { (it as? InputPort<*>)?.getIncomingSignal() }
				out.appendLine("  final_probe $prefix/v${vertice.id}(${vertice.name}) sig=${formatSignal(sig)}")
			}
			for (port in vertice.getPorts().sortedBy { it.portId }) {
				val inSig = if (port is InputPort<*>) formatSignal(port.getIncomingSignal()) else "-"
				val outSig = if (port is OutputPort<*>) formatSignal(port.getOutgoingSignal()) else "-"
				out.appendLine("  final_port $prefix/v${vertice.id}/p${port.portId} in=$inSig out=$outSig")
			}
			if (vertice is SubGraphVerticeRef && !vertice.hasDesignError) {
				val inner = vertice.getGraphIfNotBroken()
				if (inner != null) {
					dumpFinalState(inner, "$prefix/sg${vertice.id}", out)
				}
			}
		}
	}

	private fun formatSignal(signal: Any?): String = when (signal) {
		null -> "null"
		is DigitalSignal ->
			"${signal::class.simpleName}(w=${signal.bitWidth.width},hex=${signal.hexString},bin=${signal.binaryString},dec=${signal.decimalString},str=$signal)"
		else -> "${signal::class.simpleName}($signal)"
	}

	private fun formatColor(c: CompositeColor): String {
		val fg = c.foregroundColor
		val bg = c.backgroundColor
		val tx = c.textColor
		return "fg=(${fg.red},${fg.green},${fg.blue},${fg.alpha}) bg=(${bg.red},${bg.green},${bg.blue},${bg.alpha}) tx=(${tx.red},${tx.green},${tx.blue},${tx.alpha})"
	}

	private fun traceClockedComputerRuns(
		out: BufferedWriter,
		stats: TraceStats,
		systemLibrary: io.antarescircuit.jabbah.graph.library.Library,
	) {
		out.appendLine("=== CLOCKED_COMPUTER_RUNS ===")

		// 1. Tanenbaum Microcomputer with Run switch closed (multiple microcode clock cycles)
		val tanenbaumProject = UUID("d10cb564-42c2-4880-baf4-17c507b1526a")
		val tanenbaumCircuit = UUID("8eef51ac-7c2d-4e37-b7c1-732514265fba")
		for (speed in listOf(SystemSpeed.DEFAULT_SPEED, SystemSpeed.MAX_SPEED)) {
			stats.interactionRuns++
			LibraryModule.libraryHolder.l = systemLibrary
			ProjectModule.projectManagementService.open(LibraryIdentification(tanenbaumProject, null))
			traceClockedCircuit(
				out = out,
				stats = stats,
				label = "tanenbaum_run_speed_$speed",
				projectUuid = tanenbaumProject.id,
				circuitId = tanenbaumCircuit,
				speed = speed,
				durationNs = 2_000_000L,
				maxSteps = 40_000,
				beforeActivate = { graph ->
					findElementsRecursive<AbstractSwitch<*>>(graph)
						.filter { it.name?.equals("Run", ignoreCase = true) == true }
						.forEach { it.closedOnStart = true }
				}
			)
		}

		// 2. Ben Eater 8-bit computer with 10 us clock (50 full clock cycles)
		val benEaterProject = UUID("99ca287b-124d-4e16-9f2e-409bf4a6761d")
		val benEaterCircuit = UUID("60304a9f-1817-4a29-83b7-a5ebb2c62a98")
		for (speed in listOf(SystemSpeed.DEFAULT_SPEED, SystemSpeed.MAX_SPEED)) {
			stats.interactionRuns++
			LibraryModule.libraryHolder.l = systemLibrary
			ProjectModule.projectManagementService.open(LibraryIdentification(benEaterProject, null))
			traceClockedCircuit(
				out = out,
				stats = stats,
				label = "ben_eater_10us_speed_$speed",
				projectUuid = benEaterProject.id,
				circuitId = benEaterCircuit,
				speed = speed,
				durationNs = 500_000L,
				maxSteps = 40_000,
				beforeActivate = { graph ->
					findElementsRecursive<Clock>(graph).forEach { clk ->
						clk.periodOrFrequency = MagnitudeValue(10, Magnitude.Micro, SIUnit.Second)
					}
				}
			)
		}
	}

	private fun collectAllGraphs(root: Graph): List<Graph> {
		val graphs = mutableListOf<Graph>()
		val stack = ArrayDeque<Graph>()
		stack.addLast(root)
		while (stack.isNotEmpty()) {
			val g = stack.removeLast()
			graphs.add(g)
			for (el in g.elements.sortedBy { it.id }) {
				if (el is SubGraphVerticeRef && !el.hasDesignError) {
					el.getGraphIfNotBroken()?.let { stack.addLast(it) }
				}
			}
		}
		return graphs
	}

	private inline fun <reified T> findElementsRecursive(graph: Graph): List<T> {
		val result = mutableListOf<T>()
		for (g in collectAllGraphs(graph)) {
			for (el in g.elements.sortedBy { it.id }) {
				if (el is T) result.add(el)
			}
		}
		return result
	}

	private fun traceClockedCircuit(
		out: BufferedWriter,
		stats: TraceStats,
		label: String,
		projectUuid: String,
		circuitId: UUID,
		speed: Int,
		durationNs: Long,
		maxSteps: Int,
		beforeActivate: (Graph) -> Unit,
	) {
		CurrentUndefinedGateInputBehavior.value = UndefinedGateInputBehavior.ReadAs0
		val library = LibraryModule.libraryHolder.library
		val metaGraph = library.getMetaGraph(circuitId)
		val graphView: GraphView = metaGraph.graph.graphView
		val graph: Graph = graphView.graph!!

		val eventBus = EventBusImpl()
		val issueCollector = IssueCollector(eventBus = eventBus)
		val currentSystemSpeedCategory = CurrentSystemSpeedCategory(SystemSpeed(speed, eventBus), eventBus)
		val timeService = ControlledTimeService()
		val timer = ControlledTimer(timeService)
		val task = TimedSchedulerTask(CurrentSystemSpeedCategory(SystemSpeed(speed)), timer)
		val scheduler = SchedulerImpl(
			currentSystemSpeedCategory,
			timeService,
			eventBus,
			NoiseGeneratorHolder(NoNoiseGenerator()),
			task = task
		)

		val drawingViewBuilder = DrawingViewMockBuilder().withDrawingAccessor { graphView }
		val graphViewUI = mock<GraphViewUI>(MockMode.autofill)
		every { graphViewUI.drawingView } returns drawingViewBuilder.build()

		val executionController = GraphViewExecutionController(
			graphViewUI = graphViewUI,
			isRoot = true,
			rootGraphProvider = { graphView.graph },
			graphViewsProvider = { listOf(graphView) },
			applicationContextHolder = GraphApplicationContextHolder(scheduler, eventBus),
			eventBus = eventBus,
		)

		val attachedListeners = mutableListOf<Pair<Net<*>, GraphElementListener>>()
		var circuitEvents = 0

		try {
			out.appendLine("--- CIRCUIT [$label] project=$projectUuid circuit=${circuitId.id} name=${metaGraph.name} type=${graph.type.customName} speed=$speed ---")
			graph.bind(true, library)
			beforeActivate(graph)
			attachNetListeners(graph, "root", scheduler, out, attachedListeners) {
				circuitEvents++
				stats.signalEvents++
			}

			scheduler.isActive = true
			graphView.checkDesign(scheduler, eventBus)

			val steps = advanceSimulation(timeService, scheduler, durationNs, maxSteps)
			out.appendLine("  summary t=${scheduler.executionTime} steps=$steps events=$circuitEvents remainingSlots=${scheduler.numberOfRemainingSlots}")
			dumpFinalState(graph, "root", out)

			val issues = issueCollector.issues
			stats.issueEvents += issues.size
			for (issue in issues) {
				out.appendLine("  issue severity=${issue.severity} name=${issue.name} origin=${issue.origin} desc=${issue.description}")
			}
		} finally {
			for ((net, listener) in attachedListeners) {
				net.removeGraphElementListener(listener)
			}
			scheduler.isActive = false
			graph.executionStopped(scheduler)
			executionController.dispose()
			scheduler.dispose()
			currentSystemSpeedCategory.dispose()
		}
	}

	private fun traceThemeAndEdgeCases(out: BufferedWriter) {
		out.appendLine("=== EDGE_AND_THEME_CASES ===")

		// 1. Theme switch formatting and color parity (Finding 4 + BufferGate + TriStateBufferGate)
		val handler = ForwardSignalHandler(CurrentSystemSpeedCategory(SystemSpeed()))
		AntaresThemes.install("Winter")
		val widths = listOf(1, 2, 3, 4, 5, 6, 7, 8, 12, 16, 32, 64)
		for (w in widths) {
			val bw = BitWidth.of(w)
			val zero = DigitalSignalFactory.of(bw, 0UL)
			val one = DigitalSignalFactory.of(bw, 1UL)
			out.appendLine("  theme=Winter w=$w zero=${formatSignal(zero)} color=[${formatColor(zero.color)}]")
			out.appendLine("  theme=Winter w=$w one=${formatSignal(one)} color=[${formatColor(one.color)}]")
		}
		val buf5 = UnaryLogicGate(UnaryLogicGateType.Buffer, BitWidth.BW_5)
		buf5.executionInitialize(handler)
		val w5Winter = DigitalSignalFactory.of(BitWidth.BW_5, 0UL)
		out.appendLine("  theme=Winter buf5_pre color=[${formatColor(w5Winter.color)}]")

		AntaresThemes.install("Darcula")
		for (w in widths) {
			val bw = BitWidth.of(w)
			val zero = DigitalSignalFactory.of(bw, 0UL)
			val one = DigitalSignalFactory.of(bw, 1UL)
			out.appendLine("  theme=Darcula w=$w zero=${formatSignal(zero)} color=[${formatColor(zero.color)}]")
			out.appendLine("  theme=Darcula w=$w one=${formatSignal(one)} color=[${formatColor(one.color)}]")
		}
		buf5.getInput<DigitalSignal>(1).setIncomingSignal(w5Winter, handler)
		val buf5Out = buf5.getOutput<DigitalSignal>().getOutgoingSignal()!!
		out.appendLine("  theme=Darcula buf5_out=${formatSignal(buf5Out)} color=[${formatColor(buf5Out.color)}]")

		val tri5 = TriStateBufferGate(BitWidth.BW_5, Logic.POSITIVE)
		tri5.executionInitialize(handler)
		tri5.getEnablePort().setIncomingSignal(DigitalSignalFactory.of(Bit.True), handler)
		tri5.getInputPort().setIncomingSignal(w5Winter, handler)
		val tri5Out = tri5.getOutputPort().getOutgoingSignal()!!
		out.appendLine("  theme=Darcula tri5_out=${formatSignal(tri5Out)} color=[${formatColor(tri5Out.color)}]")
		AntaresThemes.install("Winter")

		// 2. Widened OR gate with negated narrower input (Finding 2)
		val orGate = NonUnaryLogicGate(NonUnaryLogicGateType.Or, PortCount.TWO, BitWidth.BW_4)
		orGate.setNegateInput(2, true)
		orGate.executionInitialize(handler)
		orGate.getInput<DigitalSignal>(2).setIncomingSignal(DefinedWord.of(BitWidth.BW_4, 0xFUL), handler)
		orGate.bitWidth = BitWidth.BW_8
		orGate.getInput<DigitalSignal>(1).setIncomingSignal(DefinedWord.of(BitWidth.BW_8, 0UL), handler)
		val orOut = orGate.getOutput<DigitalSignal>().getOutgoingSignal()!!
		out.appendLine("  widened_or_out=${formatSignal(orOut)}")

		// 3. Parameterized 5-bit DigitalCombinedNetAccess carrying a fully defined Word(16) (Finding 3)
		val paramBw5 = BitWidthExpression("W", BitWidth.BW_5)
		val port5 = DigitalPortImpl.createOutput(Logic.POSITIVE, "P5", paramBw5)
		val word16 = DigitalSignalFactory.ofBits(listOf(Bit.False, Bit.False, Bit.False, Bit.False, Bit.True))
		port5.setOutgoingSignal(word16, handler)
		val access5 = DigitalCombinedNetAccess(port5, paramBw5, 0)
		out.appendLine("  combined_access_5bit=${formatSignal(access5.assertedSignal)}")

		// 4. SampledGraphActorData with null input and non-sequential port IDs (Finding 6)
		val p4 = PortImpl<Any>(io.antarescircuit.jabbah.graph.model.PortType.INPUT).apply { portId = 4 }
		val p2 = PortImpl<Any>(io.antarescircuit.jabbah.graph.model.PortType.INPUT).apply { portId = 2 }
		val sampled = SampledGraphActorData(p4, listOf(p4, p2), force = false)
		out.appendLine("  sampled_data=${sampled.dataToString()}")

		// 5. Non-monotonic clock rollback on SchedulerImpl (Finding 5)
		var fakeNowMs = 0L
		val nonMonotonicClock = object : TimeService {
			override fun nowMillis(): Long = fakeNowMs
			override fun nowNanos(): Long = fakeNowMs * MILLION
		}
		val bus = EventBusImpl()
		val speedCat = CurrentSystemSpeedCategory(SystemSpeed(SystemSpeed.MAX_SPEED, bus), bus)
		val sched = SchedulerImpl(
			speedCat,
			nonMonotonicClock,
			bus,
			NoiseGeneratorHolder(NoNoiseGenerator()),
			ManualSchedulerTask()
		)
		val actedTimes = mutableListOf<Long>()
		val actorA = object : ActorImpl(id = 101) {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				actedTimes.add(signalHandler.executionTime)
				super.act(signalHandler, data)
			}
		}
		val actorB = object : ActorImpl(id = 102) {
			override fun act(signalHandler: SignalHandler, data: ActorData) {
				actedTimes.add(signalHandler.executionTime)
				super.act(signalHandler, data)
			}
		}
		sched.isActive = true
		val dummyData = object : ActorData {
			override fun dataToString(): String? = null
		}
		sched.requestActingAfter(actorA, 10L * MILLION, dummyData)
		sched.requestActingAfter(actorB, 20L * MILLION, dummyData)
		fakeNowMs = 100L
		val r1 = sched.execute()
		fakeNowMs = 12L
		val r2 = sched.execute()
		fakeNowMs = 20L
		val r3 = sched.execute()
		out.appendLine("  non_monotonic r1=${r1.recalculated} r2=${r2.recalculated} r3=${r3.recalculated} actedTimes=$actedTimes remaining=${sched.numberOfRemainingSlots}")
		sched.dispose()
		speedCat.dispose()

		// 6. ActorImpl synchronous listener registration during requestActingAfter & late actingVisualized (Finding 1)
		val syncLog = mutableListOf<String>()
		val actor1 = ActorImpl(id = 201)
		lateinit var lateListener: ActorListener
		val listener1 = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				syncLog.add("L1.req")
			}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				syncLog.add("L1.acted")
			}
		}
		lateListener = object : ActorListener {
			override fun actingRequested(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				syncLog.add("L2.req")
			}
			override fun acted(actor: Actor, signalHandler: SignalHandler, data: ActorData) {
				syncLog.add("L2.acted")
			}
		}
		val customHandler = object : SignalHandler by mock<SignalHandler>(MockMode.autofill) {
			override fun requestActingAfter(actor: Actor, delay: Long, data: ActorData) {
				syncLog.add("H.req")
				actor.addActorListener(lateListener)
			}
			override fun actingDone(actor: Actor, data: ActorData?) {
				syncLog.add("H.done")
			}
		}
		actor1.addActorListener(listener1)
		actor1.requestActingAfter(customHandler, 0L, dummyData)
		actor1.removeActorListener(listener1)
		actor1.removeActorListener(lateListener)
		actor1.actingVisualized(customHandler, listener1, dummyData)
		out.appendLine("  actor_sync_log=$syncLog isBreakpointAfterLateViz=${actor1.isBreakpoint}")
	}
}
