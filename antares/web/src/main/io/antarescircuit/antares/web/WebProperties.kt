package io.antarescircuit.antares.web

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.logger
import io.antarescircuit.jabbah.edit.Component
import io.antarescircuit.jabbah.edit.Editor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Describes this property of [bean] as JSON object for the web application. A [mixed] property (whose value differs
 * between the selected beans) has no value.
 */
internal fun <B : Any, V> WebProperty<B, V>.describe(bean: B, allowedChoiceIds: Set<String>? = null, mixed: Boolean = false): JsonObject {
	val property = this
	val value = if (mixed) null else get(bean)
	val choices = choices?.invoke(bean)
	val choice = choices?.firstOrNull { it.value == value }
	val readOnly = isReadOnly
	val typeId = (if (readOnly) WebPropertyType.ReadOnly else type).id
	val jsValue = when {
		choices == null -> property.toJs(value)
		readOnly -> choice?.label
		else -> choice?.id
	}
	val choiceList = if (readOnly) null else choices
		?.filter { allowedChoiceIds == null || it.id in allowedChoiceIds }
		?.map { c ->
			jObj {
				"id" to c.id
				"label" to c.label
				"color" to c.color
			}
		}
	return jObj {
		"key" to property.key
		"label" to property.label
		"type" to typeId
		"group" to property.group
		putAny("value", jsValue)
		"mixed" to mixed
		"choices" to choiceList?.let { jArr(it) }
		"min" to property.min
		"max" to property.max
		"optional" to property.optional
	}
}

/**
 * Describes and changes the properties of the current selection, or of the edited circuit if nothing is selected.
 */
internal class WebProperties(
	private val editor: () -> Editor,
	private val symbolEditor: () -> Editor,
	private val isSymbolView: () -> Boolean,
) {
	companion object {
		private val LOG by logger(WebProperties::class)
	}

	private val activeEditor get() = if (isSymbolView()) symbolEditor() else editor()

	/** The beans whose properties are displayed: the selected components, or the drawing itself. */
	private fun beans(e: Editor): List<Any> {
		val selection = e.view.selectionManager.selection
		return if (selection.isEmpty()) listOf(e.drawing) else selection.map { it.propertyOwner }
	}

	/**
	 * Properties shared by all [beans], described for the first bean. A property is shared if every bean has an
	 * editable property with the same key and type. Choices are limited to those all beans offer.
	 */
	private fun commonProperties(beans: List<Any>): List<WebProperty<Any, Any?>> {
		val first = beans.firstOrNull() ?: return emptyList()
		val firstProps = WebPropertyRegistry.propertiesOf(first)
		if (beans.size == 1) return firstProps
		val others = beans.drop(1).map { b -> WebPropertyRegistry.propertiesOf(b).filter { !it.isReadOnly }.associateBy { it.key } }
		return firstProps.filter { p -> !p.isReadOnly && others.all { it[p.key]?.type == p.type } }
	}

	/** The choice ids offered by [property] of every one of [beans], or `null` if it has no choices. */
	private fun commonChoiceIds(beans: List<Any>, key: String): Set<String>? =
		beans.map { bean -> propertyOf(bean, key)?.choices?.invoke(bean)?.map { it.id }?.toSet() ?: return null }
			.reduce { a, b -> a intersect b }

	/** Describes a multiple selection, e.g. "3 components, 2 wires". */
	private fun selectionTitle(e: Editor): String {
		val selection = e.view.selectionManager.selection
		val wires = selection.count { it is io.antarescircuit.jabbah.graph.view.EdgeView<*> }
		val components = selection.size - wires
		fun count(n: Int, one: String, many: String) = Translations.getString(if (n == 1) one else many, n)
		return listOfNotNull(
			count(components, "web.properties.component", "web.properties.components").takeIf { components > 0 },
			count(wires, "web.properties.wire", "web.properties.wires").takeIf { wires > 0 },
		).joinToString(", ")
	}

	private fun propertyOf(bean: Any, key: String) = WebPropertyRegistry.propertiesOf(bean).firstOrNull { it.key == key }

	/** Returns the display label of property [key] on the current selection, if present. */
	fun labelOf(key: String): String? = beans(activeEditor).firstOrNull()?.let { propertyOf(it, key)?.label }

	fun describe(): String {
		val e = activeEditor
		val beans = beans(e)
		val first = beans.firstOrNull() ?: return "null"
		val props = commonProperties(beans)
		return toJson(jObj {
			"title" to (if (beans.size > 1) selectionTitle(e) else WebPropertyRegistry.titleOf(first))
			"subtitle" to (if (first is Component && beans.size == 1) "#${first.id}" else "")
			"isCircuit" to (first !is Component)
			"editable" to e.view.editable
			"properties" to jArr(props.mapNotNull {
				try {
					val ids = if (beans.size > 1 && it.choices != null) commonChoiceIds(beans, it.key) ?: emptySet() else null
					val value = it.get(first)
					val mixed = beans.size > 1 && beans.any { bean -> propertyOf(bean, it.key)?.get?.invoke(bean) != value }
					it.describe(first, ids, mixed)
				} catch (t: Throwable) {
					LOG.debug("Cannot describe property ${it.key}: ${t.message}")
					null
				}
			})
		})
	}

	fun set(key: String, value: Any?) {
		val e = activeEditor
		if (!e.view.editable) return
		val beans = beans(e)
		if (commonProperties(beans).none { it.key == key }) return
		// Beans of different types have their own descriptors for the same key, e.g. a `size` choice of other values
		val targets = beans.mapNotNull { bean ->
			val property = propertyOf(bean, key) ?: return@mapNotNull null
			Target(bean, property, property.parse(bean, value, e))
		}
		if (targets.size != beans.size) return

		if (targets.any { it.property.apply != null }) {
			targets.forEach { t -> t.property.apply?.invoke(t.bean, t.value, e) }
			e.view.repaint()
			return
		}
		if (targets.any { it.property.set == null }) return
		// One command per bean type and value, all in one undoable transaction
		val commands = targets.groupBy { it.bean::class to it.value }.values.map { group ->
			val property = group.first().property
			propertyCommand(e, property.baseKey, property.baseKeyParams, group.map { it.bean }, group.first().value, property.get, setter = property.set!!)
		}.filter { it.valueChanged }
		runCommands(e, commands)
	}

	private class Target(val bean: Any, val property: WebProperty<Any, Any?>, val value: Any?)
}
