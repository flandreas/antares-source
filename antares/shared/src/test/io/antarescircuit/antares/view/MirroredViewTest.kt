package io.antarescircuit.antares.view

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.PortCount
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.arithmetic.BitExtenderView
import io.antarescircuit.antares.view.arithmetic.CounterView
import io.antarescircuit.antares.view.arithmetic.RandomView
import io.antarescircuit.antares.view.flipflop.DFlipFlopView
import io.antarescircuit.antares.view.flipflop.JKFlipFlopView
import io.antarescircuit.antares.view.flipflop.SRFlipFlopView
import io.antarescircuit.antares.view.flipflop.TFlipFlopView
import io.antarescircuit.antares.view.plexer.DemultiplexerView
import io.antarescircuit.antares.view.plexer.MultiplexerView
import io.antarescircuit.antares.view.register.RegisterView
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.view.arithmetic.*
import kotlin.test.Test
import kotlin.test.assertEquals

class MirroredViewTest {

    init {
        AntaresTestRule.configure()
    }

    @Test
    fun shouldKeepRegisterMirroredWhenChangingBitWidth() {
        for (vertical in listOf(false, true)) {
            val view = RegisterView()
            checkGeometry(view, vertical) { view.bitWidth = BitWidth.BW_16 }
        }
    }

    @Test
    fun shouldKeepArithmeticViewsMirroredWhenChangingBitWidth() {
        for (view in listOf(
            AdderView(), SubtractorView(), ComparatorView(), DividerView(),
            MultiplierView(), NegatorView(), ShifterView(),
        )) {
            checkGeometry(view) { view.bitWidth = BitWidth.BW_16 }
        }
    }

    @Test
    fun shouldKeepFlipFlopsMirroredWhenChangingPresetClearVisibility() {
        for (view in listOf(DFlipFlopView(), JKFlipFlopView(), SRFlipFlopView(), TFlipFlopView())) {
            checkGeometry(view) { view.usePresetClear = !view.usePresetClear }
        }
    }

    @Test
    fun shouldKeepCounterMirroredWhenChangingBitWidth() {
        val view = CounterView()
        checkGeometry(view) { view.bitWidth = BitWidth.BW_16 }
    }

    @Test
    fun shouldKeepRandomMirroredWhenChangingBitWidth() {
        val view = RandomView()
        checkGeometry(view) { view.bitWidth = BitWidth.BW_16 }
    }

    @Test
    fun shouldKeepBitExtenderMirroredWhenChangingBitWidth() {
        val view = BitExtenderView()
        checkGeometry(view) { view.outputBitWidth = BitWidth.BW_16 }
    }

    @Test
    fun shouldKeepPlexersMirroredWhenChangingDataWidth() {
        for (view in listOf(MultiplexerView(), DemultiplexerView())) {
            view.selectorBitsCount = PortCount.THREE
            checkGeometry(view) { view.bitWidth = BitWidth.BW_16 }
        }
    }

    private fun checkGeometry(
        view: OrientableRectangularVerticeView<*>,
        vertical: Boolean = true,
        change: () -> Unit,
    ) {
        try {
            view.isHorizontallyMirrored = true
            view.isVerticallyMirrored = vertical
            val bounds = Rectangle2D(view.bounds)
            fun pinsOf(candidate: OrientableRectangularVerticeView<*>) =
                candidate.getPortViews().map { it.connectionPoint to it.direction }

            val pins = pinsOf(view)
            fun check(candidate: OrientableRectangularVerticeView<*>) {
                assertEquals(true, candidate.isHorizontallyMirrored)
                assertEquals(vertical, candidate.isVerticallyMirrored)
                assertEquals(bounds, candidate.bounds, view::class.simpleName)
                assertEquals(pins, pinsOf(candidate), view::class.simpleName)
            }
            change()
            check(view)
            val clone = view.doClone() as OrientableRectangularVerticeView<*>
            try {
                check(clone)
            } finally {
                clone.dispose()
            }
        } finally {
            view.dispose()
        }
    }
}
