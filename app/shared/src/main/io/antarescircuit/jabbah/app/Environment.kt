package io.antarescircuit.jabbah.app

import io.antarescircuit.jabbah.base.Module
import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.JsExportable

/**
 * Defines the environments in which an [Application] runs.
 * The current environment of an [Application] can be determined at start-up as command line arguments.
 * [Modules][Module] can then register corresponding values in [Properties].
 *
 * @property names the possible names to be used as command line argument value
 */
@JsExportable
enum class Environment(
	private val names: Set<String>
) {
	Development(setOf("development", "dev")),
	Production(setOf("production", "prod"));

	companion object {
		fun withName(name: String): Environment =
			values().firstOrNull { it.names.contains(name.lowercase()) }
				?: throw IllegalArgumentException("unknown environment $name")
	}
}