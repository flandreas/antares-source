package io.antarescircuit.jabbah.draw.view

/** Counts the frames a [CanvasJs] painted and the time they took, by kind of repaint. */
internal class RenderStats {

	enum class Kind { FULL, PARTIAL, SCROLL }

	private val counts = IntArray(Kind.entries.size)
	private val times = DoubleArray(Kind.entries.size)
	private var maxTime = 0.0

	fun record(kind: Kind, ms: Double) {
		counts[kind.ordinal]++
		times[kind.ordinal] += ms
		if (ms > maxTime) maxTime = ms
	}

	/** `{"full": {"frames", "ms"}, "partial": …, "scroll": …, "maxMs"}` */
	fun toJson(): String {
		val kinds = Kind.entries.joinToString(",") {
			"\"${it.name.lowercase()}\":{\"frames\":${counts[it.ordinal]},\"ms\":${times[it.ordinal]}}"
		}
		return "{$kinds,\"maxMs\":$maxTime}"
	}
}
