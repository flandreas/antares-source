package io.antarescircuit.jabbah.graph.library

import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.swing.EGBL
import io.antarescircuit.jabbah.edit.auth.Authorizer
import io.antarescircuit.jabbah.edit.auth.Operation
import io.antarescircuit.jabbah.edit.model.text.TranslatableText
import io.antarescircuit.jabbah.edit.properties.TranslatablePropertyEditor
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.model.GraphType
import io.antarescircuit.jabbah.graph.model.module.GraphModelModule
import java.awt.Component
import java.awt.Dimension
import java.awt.Frame
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.*

data class NewMetaGraphInfo(
	val name: TranslatableText,
	val type: GraphType
)

/**
 * A [JPanel] for collecting the input used for creating a new [MetaGraph].
 * @param type the optionally pre-set [GraphType]. If set, the user can't choose it
 */
class NewMetaGraphPanel(
	name: TranslatableText? = null,
	type: GraphType? = null
) : JPanel() {

	companion object {
		fun showAsDialog(
			parent: Component = Frame.getFrames()[0],
			name: TranslatableText? = null,
			type: GraphType? = null
		): NewMetaGraphInfo? {
			val panel = NewMetaGraphPanel(name, type)
			val optionPane = JOptionPane(panel, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION)
			val dialog = optionPane.createDialog(parent, Translations.getString("library.action.newGraph.name"))

			dialog.addWindowFocusListener(object : WindowAdapter() {
				override fun windowGainedFocus(event: WindowEvent) {
					// Let the option pane finish assigning its initial focus before focusing the name.
					SwingUtilities.invokeLater { panel.nameField.textComponent.requestFocusInWindow() }
					dialog.removeWindowFocusListener(this)
				}
			})

			try {
				dialog.isVisible = true
				return when (optionPane.value) {
					JOptionPane.OK_OPTION -> NewMetaGraphInfo(panel.nameField.value as TranslatableText, panel.typeField.selectedItem as GraphType)
					else -> null
				}
			} finally {
				dialog.dispose()
			}
		}
	}

	private val nameLabel = Translations.getString("library.action.newGraph.property.name")
	private val nameField = TranslatablePropertyEditor(nameLabel)

	private val typeLabel = Translations.getString("library.action.newGraph.property.type")
	private val typeField = JComboBox<GraphType>()

	init {
		fillGraphTypes()
		name?.let { nameField.value = it }
		type?.let {
			typeField.selectedItem = it
			typeField.isEnabled = false
		}

		buildUI()
	}

	private fun fillGraphTypes() {
		GraphModelModule.graphTypeRegistry.graphTypes
			.filter { Authorizer.isCurrentUserAuthorizedTo(Operation.View, it) }
			.forEach { typeField.addItem(it) }
		typeField.selectedItem = GraphModelModule.graphTypeRegistry.default
	}

	private fun buildUI() {
		val inset = 5
		var row = 0
		val rowDist = 5
		layout = EGBL.getLayout()

		// Name

		EGBL.add(
			this,
			JLabel("$nameLabel:"),
			0, row,    // x, y
			1, 1,    // width, height
			0.0, 0.0,    // weightX, weightY
			EGBL.WEST,    // anchor
			EGBL.NONE,    // fill
			0, inset, 0, 0
		)

		nameField.customEditor.preferredSize = Dimension(width, nameField.customEditor.preferredSize.height)
		nameField.customEditor.minimumSize = Dimension(width, nameField.customEditor.preferredSize.height)

		EGBL.add(
			this,
			nameField.customEditor,
			1, row++,
			EGBL.REMAINDER, 1,
			0.0, 0.0,
			EGBL.WEST,
			EGBL.HORIZONTAL,
			0, 10, 0, inset
		)

		// Type

		EGBL.add(
			this,
			JLabel("$typeLabel:"),
			0, row,    // x, y
			1, 1,    // width, height
			0.0, 0.0,    // weightX, weightY
			EGBL.WEST,    // anchor
			EGBL.NONE,    // fill
			rowDist, inset, 0, 0
		)

		EGBL.add(
			this,
			typeField,
			1, row++,
			EGBL.REMAINDER, 1,
			0.0, 0.0,
			EGBL.WEST,
			EGBL.NONE,
			rowDist, 10, 0, inset
		)

		// Filler

		val filler = JPanel()
		EGBL.add(
			this,
			filler,
			10, ++row,
			EGBL.REMAINDER, EGBL.REMAINDER,
			1.0, 1.0,
			EGBL.NORTHWEST,
			EGBL.BOTH
		)
	}
}
