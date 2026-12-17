package io.antarescircuit.jabbah.graph.model

import io.antarescircuit.jabbah.execution.SignalHandler

/**
 * Defines an execution context that can be set in [SignalHandler.executionContext]
 * used to detect signal conflicts on [Nets][Net].
 */
data class GraphExecutionContext<T: Any>(
	val netSignalApplier: NetSignalApplier<T> = DefaultNetSignalApplier()
)

interface NetSignalApplier<T : Any> {

	/**
	 * Whether [replaceOwnUndefinedSignals] always returns `SignalReplacement(outgoingSignal, outputPort)`
	 * unchanged when `outputPort.combinedNets` is empty or `!outputPort.isOutputPartiallyUndefined`.
	 */
	val onlyReplacesUndefinedOnCombinedNets: Boolean get() = false

	/**
	 * Returns `true` if signals [a] and [b] can be applied onto the same [Net]
	 * by different [OutputPorts][OutputPort] at the same time.
	 */
	fun signalsAreConsistent(a: T?, b: T?): Boolean

	fun replaceOwnUndefinedSignals(outputPort: OutputPort<T>, outgoingSignal: T?, signalHandler: SignalHandler): SignalReplacement<T>
}

open class DefaultNetSignalApplier<T : Any> : NetSignalApplier<T> {

	override val onlyReplacesUndefinedOnCombinedNets: Boolean get() = true

	override fun signalsAreConsistent(a: T?, b: T?): Boolean =
		SignalUtil.equals(a, b)

	override fun replaceOwnUndefinedSignals(
		outputPort: OutputPort<T>,
		outgoingSignal: T?,
		signalHandler: SignalHandler
	): SignalReplacement<T> {
		val combinedNets = outputPort.combinedNets
		val combinedCount = combinedNets.size
		if (combinedCount == 0 || !outputPort.isOutputPartiallyUndefined) {
			return SignalReplacement(outgoingSignal, outputPort)
		}

		val portImpl = outputPort as? io.antarescircuit.jabbah.graph.model.port.PortImpl<T>
		var currentSignal = outgoingSignal
		var originPort = outputPort

		// First replace undefined signal with signals from other consistent accesses
		// Tuning: Index loops and cached accesses avoid allocating iterators or scanning accesses repeatedly
		for (n in 0 until combinedCount) {
			val combinedNet = combinedNets[n]
			val thisAccess = portImpl?.ownAccessAt(n) ?: combinedNet.accessOf(outputPort)!!
			if (thisAccess.isPartiallyUndefined) {
				combinedNet.getConsistentAccess(signalHandler)?.let { consistentAccess ->
					currentSignal = thisAccess.replaceUndefinedFrom(currentSignal, consistentAccess.assertedSignal, signalHandler)
					originPort = consistentAccess.port
				}
				combinedNet.revokeSignal()
			}
		}

		// Then replace undefined signals with signals from other weak accesses
		for (n in 0 until combinedCount) {
			val combinedNet = combinedNets[n]
			val thisAccess = portImpl?.ownAccessAt(n) ?: combinedNet.accessOf(outputPort)!!
			if (thisAccess.isPartiallyUndefined) {
				combinedNet.firstWeakOutputPort?.let { weakPortToActivate ->
					val weakSignal = weakPortToActivate.weakBehaviour!!.activateWeakOutput(thisAccess.assertedSignal, weakPortToActivate, signalHandler)
					currentSignal = thisAccess.replaceUndefinedFrom(currentSignal, weakSignal, signalHandler)
					originPort = weakPortToActivate
				}
				combinedNet.revokeSignal()
			}
		}

		return SignalReplacement(currentSignal, originPort)
	}
}