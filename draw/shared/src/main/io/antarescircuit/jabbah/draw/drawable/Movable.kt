package io.antarescircuit.jabbah.draw.drawable

import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.DrawableContainer

/**
 * Represents a [Locatable] that can be moved interactively.
 */
interface Movable : Locatable {

	companion object {

		/** Moves a [Collection] of [Locatable]s all by the same offset.*/
		fun moveBy(movables: Collection<Movable>, offset: Point2D) {
			moveBy(movables, offset.x, offset.y)
		}

		/**
		 * Wraps each move of several [Movable]s by [moveBy], so that other modules can defer work until all have
		 * moved, e.g. laying out wires.
		 */
		var moveScope: (move: () -> Unit) -> Unit = { it() }

		fun moveBy(movables: Collection<Movable>, dx: Double, dy: Double) {
			// A set, as each Movable may look up others, e.g. wires their ends
			val movableSet = movables as? Set<Movable> ?: movables.toHashSet()
			moveScope {
				movables.forEach { it.prepareMoveBy(movableSet) }
				movables.forEach { it.moveBy(dx, dy) }
				movables.forEach { it.completeMoveBy() }
			}
		}
	}

	/** The unique identification of this [Movable] in its containing [DrawableContainer]. */
	val id: Int

	/** Informs this [Movable] that it is about to be moved together with other [Movable]s.*/
	fun prepareMoveBy(components: Collection<Movable>) {}

	/** Informs this [Movable] that moving previously announced by [prepareMoveBy] has been completed for all [Movable]s.*/
	fun completeMoveBy() {}
}