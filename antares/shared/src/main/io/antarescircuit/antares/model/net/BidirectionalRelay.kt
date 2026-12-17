package io.antarescircuit.antares.model.net

import io.antarescircuit.antares.model.port.DigitalPort

/** Decides the direction of a part that relays signals between two sides, like a [BidirectionalSplitter] or a closed switch. */
object BidirectionalRelay {

	/**
	 * Returns `true` if a change of [changedSide] is forwarded to [otherSide]. If [changedSide] was released while
	 * [otherSide] is driven by others, [otherSide] is forwarded instead, since forwarding the release would override it.
	 */
	fun forwardsChangedSide(changedSide: List<DigitalPort>, otherSide: List<DigitalPort>): Boolean =
		!(isReleased(changedSide) && isDrivenByOthers(otherSide))

	private fun isReleased(ports: List<DigitalPort>): Boolean {
		for (i in 0 until ports.size) {
			val incoming = ports[i].getIncomingSignal()
			if (incoming != null && !incoming.isFullyUndefined) return false
		}
		return true
	}

	/** Returns `true` if any of [ports] receives a defined signal other than the one the relay sends. */
	private fun isDrivenByOthers(ports: List<DigitalPort>): Boolean {
		for (i in 0 until ports.size) {
			val p = ports[i]
			val incoming = p.getIncomingSignal()
			if (incoming != null && !incoming.isFullyUndefined && incoming != p.getOutgoingSignal()) {
				return true
			}
		}
		return false
	}
}
