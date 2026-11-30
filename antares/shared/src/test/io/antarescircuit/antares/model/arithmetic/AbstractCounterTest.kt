package io.antarescircuit.antares.model.arithmetic

import dev.mokkery.MockMode
import dev.mokkery.mock
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import io.antarescircuit.jabbah.graph.model.InputPort
import kotlin.test.assertEquals
import kotlin.test.assertTrue

abstract class AbstractCounterTest {

    protected val signalHandler: SignalHandler = mock(MockMode.autofill)

    protected fun calculate(counter: Counter, inputPort: InputPort<DigitalSignal>) {
        Counter.CALCULATOR.calculate(counter, counter.createActorData(inputPort), signalHandler)
    }

    protected fun setOutputEnableLevel(counter: Counter, level: Boolean) {
        counter.enableOutput.setIncomingSignal(DigitalSignalFactory.of(level), signalHandler)
        calculate(counter, counter.enableOutput)
    }

    protected fun assertDataOutput(counter: Counter, expectedValue: ULong) {
        var actualValue = 0UL

        for (i in 0 until counter.branchCount.count) {
            val v = counter.getDataOutput(i).getOutgoingSignal()!!.toLong()!!
            actualValue += v.shl(i * counter.dataElementBitWidth.width)
        }

        assertEquals(expectedValue, actualValue)
    }

    protected fun assertCarryOutput(counter: Counter, expectedValue: Boolean) {
        assertEquals(expectedValue, counter.carryOutOutput.getOutgoingSignal()!!.bitAt(0).isSet)
    }

    protected fun assertUndefinedDataOutput(counter: Counter) {
        for (i in 0 until counter.branchCount.count) {
            assertTrue(counter.getDataOutput(i).getOutgoingSignal()!!.isFullyUndefined)
        }
    }
}