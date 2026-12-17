package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.signal.DefinedWord
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.jabbah.graph.model.DefaultNetSignalApplier
import io.antarescircuit.jabbah.graph.model.Net

/**
 * The standard Antares [NetSignalApplier<DigitalSignal>] that regards differing signals
 * on the same [Net] as conflicts.
 */
object ConflictDigitalNetSignalApplier : DefaultNetSignalApplier<DigitalSignal>() {

	override fun signalsAreConsistent(a: DigitalSignal?, b: DigitalSignal?): Boolean {
		if (a == null) return false
		if (a === b) return true
		if (a is DefinedWord && b is DefinedWord) {
			if (a.bitWidthWidth != b.bitWidthWidth) return false
			return if (a.bitWidthWidth <= 32) a.intValue == b.intValue else a.longValue == b.longValue
		}
		return a.isConsistentWith(b)
	}
}