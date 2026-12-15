package io.antarescircuit.jabbah.graph.ui

import io.antarescircuit.jabbah.base.UUID
import io.antarescircuit.jabbah.base.swing.UiUtil
import io.antarescircuit.jabbah.graph.MetaGraph
import io.antarescircuit.jabbah.graph.library.ContainerLibraryElement
import io.antarescircuit.jabbah.graph.model.GraphType
import java.awt.Image
import java.awt.RenderingHints
import java.awt.Transparency
import java.awt.image.BufferedImage
import javax.swing.Icon
import javax.swing.ImageIcon


/** Provides [MetaGraph] icons by [GraphType], with overrides for individual library entries. */
object MetaGraphIconProvider {

	private val icons = mutableMapOf<IconKey, Icon>()
    private val libraryIcons = mutableMapOf<UUID, ImageIcon>()

	private val images = mutableMapOf<GraphType, Image>()

    fun registerLibraryIcon(uuid: UUID, path: String) {
        libraryIcons[uuid] = UiUtil.themedIcon(path)
    }

	fun register(type: GraphType, current: Boolean, scripted: Boolean, icon: Icon) {
		icons[IconKey(type, current, scripted)] = icon
	}

	fun provideIcon(type: GraphType, current: Boolean, scripted: Boolean): Icon {
		return icons[IconKey(type, current, scripted)]!!
	}

    fun provideIcon(element: ContainerLibraryElement, current: Boolean): Icon {
        if (!current) libraryIcons[element.uuid]?.let { return it }
        return provideIcon(element.graphType, current, scripted = false)
    }

    fun provideImage(element: ContainerLibraryElement): Image =
        libraryIcons[element.uuid]?.image ?: provideImage(element.graphType)

	fun provideImage(type: GraphType): Image {
		return images.getOrPut(type) {
			val icon = icons[IconKey(type, current = false, scripted = false)]!!
			val image = BufferedImage(icon.iconWidth, icon.iconHeight, Transparency.TRANSLUCENT)
			val g = image.createGraphics()
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
			icon.paintIcon(null, g, 0, 0)
			image
		}
	}

	private data class IconKey(
		val type: GraphType,
		val current: Boolean,
		val scripted: Boolean
	)
}