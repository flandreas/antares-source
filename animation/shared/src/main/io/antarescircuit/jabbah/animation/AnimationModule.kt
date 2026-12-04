package io.antarescircuit.jabbah.animation

import io.antarescircuit.jabbah.base.AbstractModule
import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.base.time.SystemSpeed

/**
 * Module definitions for the [io.antarescircuit.jabbah.animation] module.
 */
object AnimationModule : AbstractModule() {

	val constantSpeedAnimator = AnimatorImpl(
		SystemSpeed(SystemSpeed.MAX_SPEED),
		System.createTimer(),
		// This singleton can predate UI installation. Use the current dispatcher for UI effects
		// even when its timer was created by the headless JVM timer factory.
		dispatcher = { System.invokeLater(it) },
	)

	override fun initialize() {
		configureProperties(BaseModule.properties)
	}

	override fun resetDependencies() {}

	private fun configureProperties(@Suppress("UNUSED_PARAMETER") properties: Properties) {
		// empty
	}
}
