package io.antarescircuit.antares.model.addressable

import io.antarescircuit.antares.AntaresTestRule
import io.antarescircuit.antares.model.signal.Bit
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignalFactory
import io.antarescircuit.jabbah.execution.SignalHandler
import dev.mokkery.MockMode
import dev.mokkery.mock
import kotlin.test.Test
import kotlin.test.assertEquals

class RAMCalculatorTest {

	private val calculator = RAMCalculator()
	private val signalHandler: SignalHandler = mock(MockMode.autofill)

	init {
		AntaresTestRule.configure()
	}

	/** ---- Clocked tests */

	@Test
	fun shouldWrite() {
		val ram = createRam(true)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)
		ram.getDataPort().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 99L), signalHandler)
		ram.getClockInput()!!.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getClockInput()!!), signalHandler)

		assertEquals(99UL, ram.read(1))
	}

	@Test
	fun shouldNotWriteWhenNotEnabled() {
		val ram = createRam(true)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)
		ram.getDataPort().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 99L), signalHandler)
		ram.getClockInput()!!.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getClockInput()), signalHandler)

		assertEquals(0UL, ram.read(1))
	}

	@Test
	fun shouldUndefineDataWhenWriteEnabled() {
		val ram = createRam(true)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getClockInput()), signalHandler)

		assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
	}

	@Test
	fun shouldUndefineDataWithUndefinedAddressClocked() {
		val ram = createRam(true)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_8, Bit.Undefined), signalHandler)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getAddressInput()), signalHandler)

		assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
	}

	@Test
	fun shouldRead() {
		val ram = createRam(true)
		ram.write(1, 99UL)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getAddressInput()), signalHandler)

		assertEquals(DigitalSignalFactory.of(BitWidth.BW_8, 99L), ram.getDataPort().getOutgoingSignal())
	}

	/** ---- Unclocked tests */

	@Test
	fun shouldWriteUnclocked() {
		val ram = createRam(false)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)
		ram.getDataPort().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 99L), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getDataPort()), signalHandler)

		assertEquals(99UL, ram.read(1))
	}

	@Test
	fun shouldWriteUnclockedWhenWriteEnableRises() {
		val ram = createRam(false)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)
		ram.getDataPort().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 99L), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getWriteInput()), signalHandler)

		assertEquals(99UL, ram.read(1))
		assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
	}

	@Test
	fun shouldNotWriteUnclockedWhenWriteEnableUndefined() {
		val ram = createRam(false)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)
		ram.getDataPort().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 99L), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.undefined(BitWidth.BW_1), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getWriteInput()), signalHandler)

		assertEquals(0UL, ram.read(1))
		assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
	}

	@Test
	fun shouldNotReadWhenNotEnabled() {
		val ram = createRam(false)
		ram.write(1, 99UL)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getAddressInput()), signalHandler)

		assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
	}

	@Test
	fun shouldReadUnclocked() {
		val ram = createRam(false)
		ram.write(1, 99UL)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getAddressInput()), signalHandler)

		assertEquals(DigitalSignalFactory.of(BitWidth.BW_8, 99L), ram.getDataPort().getOutgoingSignal())
	}

	@Test
	fun shouldUndefineDataWithUndefinedAddress() {
		val ram = createRam(false)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_8, Bit.Undefined), signalHandler)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getAddressInput()), signalHandler)

		assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
	}

	@Test
	fun shouldNotWriteWithUndefinedData() {
		val ram = createRam(false)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_8, Bit.False), signalHandler)
		ram.getDataPort().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_8, Bit.Undefined), signalHandler)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getDataPort()), signalHandler)

		assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
	}

	@Test
	fun shouldOutputDataWhenChangingManuallyUnclocked() {
		val ram = createRam(false)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.allOf(BitWidth.BW_8, Bit.False), signalHandler)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)

		ram.setDataAt(0, 255UL, signalHandler)
		calculator.calculate(ram, ram.createActorData(null), signalHandler)

		assertEquals(DigitalSignalFactory.of(BitWidth.BW_8, 255), ram.getDataPort().getOutgoingSignal())
	}

	/** ---- [RAMCalculatorTest] */

	@Test
	fun shouldWriteDataWiderThanIntWithoutTruncation() {
		val ram = createRam(true, dataWidth = BitWidth.of(40))
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_8, 1L), signalHandler)
		ram.getDataPort().setIncomingSignal(DigitalSignalFactory.of(BitWidth.of(40), 0xF0_8000_0000UL), signalHandler)
		ram.getClockInput()!!.setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getClockInput()!!), signalHandler)

		assertEquals(0xF0_8000_0000UL, ram.read(1))
	}

	@Test
	fun shouldUndefineDataForAddressBeyondMemoryRange() {
		val ram = createRam(true, addressWidth = BitWidth.BW_32)
		ram.getChipSelectInput().setIncomingSignal(DigitalSignalFactory.of(true), signalHandler)
		ram.getWriteInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getClearInput().setIncomingSignal(DigitalSignalFactory.of(false), signalHandler)
		ram.getAddressInput().setIncomingSignal(DigitalSignalFactory.of(BitWidth.BW_32, 0x8000_0000UL), signalHandler)

		calculator.calculate(ram, ram.createActorData(ram.getAddressInput()), signalHandler)

		assertEquals(DigitalSignalFactory.undefined(BitWidth.BW_8), ram.getDataPort().getOutgoingSignal())
	}

	private fun createRam(clocked: Boolean, addressWidth: BitWidth = BitWidth.BW_8, dataWidth: BitWidth = BitWidth.BW_8): RAM {
		val ram = RAM(clocked)
		ram.addressWidth = addressWidth
		ram.dataWidth = dataWidth
		return ram
	}
}