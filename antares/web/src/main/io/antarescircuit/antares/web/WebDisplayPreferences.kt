package io.antarescircuit.antares.web

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.DigitalSignalNotation
import io.antarescircuit.antares.model.signal.DigitalSignalRepresentation
import io.antarescircuit.antares.view.net.DigitalEdgeView
import io.antarescircuit.antares.view.net.tunnel.TunnelViewFace
import io.antarescircuit.antares.view.output.LightColor
import io.antarescircuit.antares.view.symbolstyle.SymbolStyle
import io.antarescircuit.jabbah.base.PreferencesChangedEvent
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.module.BaseModule
import io.antarescircuit.jabbah.edit.Look
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * The desktop's circuit display preferences that the web editor offers. The page stores the user's choices and passes
 * them at start ([apply]), before views read them; most are read only once, so changing them restarts the editor.
 */
internal object WebDisplayPreferences {

	private class Preference(val key: String, val labelKey: String, val choices: (() -> List<Pair<String, String>>)? = null)

	private fun <T : Any> choices(values: () -> List<T>, id: (T) -> String): () -> List<Pair<String, String>> =
		{ values().map { id(it) to it.toString() } }

	private val PREFERENCES = listOf(
		Preference(SymbolStyle.PROP_SYMBOL_STYLE, "antares.action.symbolStyle", choices({ SymbolStyle.entries }) { it.customName }),
		Preference(
			DigitalSignalRepresentation.PROP_DEFAULT_SIGNAL_REPRESENTATION,
			"element.property.DigitalGraphView.signalRepresentation.name",
			choices({ DigitalSignalRepresentation.entries }) { it.customName },
		),
		Preference(
			DigitalSignalNotation.PROP_DIGITAL_SIGNAL_NOTATION,
			"antares.preferences.DigitalSignalNotation",
			choices({ DigitalSignalNotation.entries }) { it.customName },
		),
		Preference(LightColor.PROP_DEFAULT_LIGHT_COLOR, "element.property.DigitalGraphView.lightColor.name", choices({ LightColor.PREDEFINED }) { it.customName }),
		Preference(TunnelViewFace.PROP_TUNNEL_FACE, "antares.preference.TunnelViewFace", choices({ TunnelViewFace.entries }) { it.customName }),
		Preference(DigitalEdgeView.PROP_WIDE_BUS_STROKE, "antares.preference.wideBusStroke"),
		Preference(Look.PROP_FILL_BASIC_COMPONENTS, "antares.preference.fillBasicComponents"),
		Preference(DigitalPort.PROP_ADJUST_BIT_WIDTH, "antares.preference.adjustBitWidth"),
	)

	/**
	 * Applies the user's [preferences] (key to value, as [describe] lists them) over the modules' defaults, like the
	 * desktop loads its preference file. Unknown keys and values are ignored, so stale choices can't break the start.
	 */
	fun apply(preferences: JsonObject) {
		val properties = BaseModule.properties
		for (p in PREFERENCES) {
			val value = preferences[p.key]?.jsonPrimitive?.contentOrNull ?: continue
			val valid = p.choices?.invoke()?.any { it.first == value } ?: (value == "true" || value == "false")
			if (valid) properties.load(p.key, value)
		}
		BaseModule.eventBus.post(PreferencesChangedEvent(properties))
	}

	/** The preferences with their translated labels, current values and choices (booleans have none). */
	fun describe(): String = toJson(PREFERENCES.map { p ->
		val properties = BaseModule.properties
		jObj {
			"key" to p.key
			"label" to Translations.getString(p.labelKey)
			"value" to if (p.choices != null) properties.getString(p.key) else properties.getBoolean(p.key).toString()
			"choices" to p.choices?.let { c -> jArr(c().map { (id, label) -> jObj { "id" to id; "label" to label } }) }
		}
	})
}
