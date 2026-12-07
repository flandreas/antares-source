package io.antarescircuit.antares.view.net.tunnel

import io.antarescircuit.jabbah.edit.Look.SCALE
import io.antarescircuit.antares.view.net.tunnel.TunnelView.Companion.SIZE
import io.antarescircuit.antares.view.port.AbstractAntaresPortView
import io.antarescircuit.jabbah.base.EnumProperty
import io.antarescircuit.jabbah.base.Properties
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.Translations
import io.antarescircuit.jabbah.base.geom.Path
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.drawable.Transparent
import io.antarescircuit.jabbah.draw.graphics.Color
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.graph.GraphApplicationContext

enum class TunnelViewFace(
	override val customName: String
) : EnumProperty<TunnelViewFace> {

	TUNNEL("tunnel") {

		override val labelDist: Int get() = SCALE

		override fun drawShadow(view: TunnelView, context: DrawContext) {
			if (view.shadow) {
				DropShadow.draw(context, view.transparency) {
					context.g.fillRect(view.xInt, view.yInt, SIZE, SIZE)
				}
			}
		}

		override fun draw(view: TunnelView, context: DrawContext, background: Color) {
			context.g.color = if (context.useContextColors) {
				Transparent.applyTo(view.transparency, context.color!!.backgroundColor)
			} else {
				background
			}
			context.g.fillRect(view.xInt, view.yInt, SIZE, SIZE)

			context.g.color = Transparent.applyTo(view.transparency, context.chooseForeground(view.foregroundColor))
			context.g.stroke = view.stroke
			context.g.drawRect(view.xInt, view.yInt, SIZE, SIZE)

			if (context.castedAppContext<GraphApplicationContext>()!!.showNetState) {
				context.g.color = Transparent.applyTo(view.transparency, view.model.getInOrOutSignal().color.foregroundColor)
			}

			// Draw tunnel entry
			context.translatedAndRotated(view.xInt + SIZE / 2.0, 0.0, view.rotation.inverse().angle) {
				it.g.fillOval(-SIZE / 4, -SIZE / 4, SIZE / 2, SIZE / 2)
				it.g.fillRect(-SIZE / 4, 0, SIZE / 2, SIZE / 4)
			}
		}
	},

	ARROW ("arrow") {

		private val outPath = System.createPath()
			.moveTo(0, 0)
			.lineTo(3.0 * SCALE, -1.5 * SCALE)
			.lineTo(3.0 * SCALE, 1.5 * SCALE)
			.close()

		private val inPath = System.createPath()
			.moveTo(3.0 * SCALE, 0.0)
			.lineTo(0.0, -1.5 * SCALE)
			.lineTo(0.0, 1.5 * SCALE)
			.close()

		private val inOutPath = System.createPath()
			.moveTo(0, 0)
			.lineTo(1.0 * SCALE, -1.5 * SCALE)
			.lineTo(1.0 * SCALE, 1.5 * SCALE)
			.close()
			.moveTo(3.0 * SCALE, 0.0)
			.lineTo(2.0 * SCALE, -1.5 * SCALE)
			.lineTo(2.0 * SCALE, 1.5 * SCALE)
			.close()

		override val labelDist: Int get() = 0

		override fun drawShadow(view: TunnelView, context: DrawContext) {
			if (view.shadow) {
				DropShadow.draw(context, view.transparency) {
					context.translated(AbstractAntaresPortView.LENGTH.toDouble(), 0.0) { it.g.fill(getPath(view)) }
				}
			}
		}
		override fun draw(view: TunnelView, context: DrawContext, background: Color) {
			context.g.translate(AbstractAntaresPortView.LENGTH.toDouble(), 0.0)

			// Fill global TunnelViews with the component's foreground color

			if (context.castedAppContext<GraphApplicationContext>()!!.showNetState) {
				context.g.color = Transparent.applyTo(view.transparency, view.model.getInOrOutSignal().color.foregroundColor)
			} else {
				context.g.color = if (context.useContextColors) {
					if (view.isGlobal) {
						context.color!!.foregroundColor
					} else {
						context.color!!.backgroundColor
					}
				} else {
					if (view.isGlobal) {
						view.foregroundColor
					} else {
						background
					}
				}
			}
			context.g.fill(getPath(view))

			context.g.color = Transparent.applyTo(view.transparency, context.chooseForeground(view.foregroundColor))

			context.g.stroke = view.stroke
			context.g.draw(getPath(view))

			context.g.translate(-AbstractAntaresPortView.LENGTH.toDouble(), 0.0)
		}

		private fun getPath(view: TunnelView): Path =
			when (view.flowDirection) {
				TunnelFlowDirection.Undefined -> outPath
				TunnelFlowDirection.In -> inPath
				TunnelFlowDirection.Out -> outPath
				TunnelFlowDirection.InOut -> inOutPath
			}
	};

	companion object {

		/** The name of the [String] property in [Properties] designating the [TunnelViewFace]'s custom name.*/
		const val PROP_TUNNEL_FACE = "io.antarescircuit.antares.view.net.tunnelFace"

		fun withName(customName: String): TunnelViewFace {
			for (tunnelViewFace in entries) {
				if (tunnelViewFace.customName == customName) {
					return tunnelViewFace
				}
			}
			throw IllegalArgumentException("Unknown TunnelViewFace '$customName'")
		}
	}

	abstract val labelDist: Int
	abstract fun drawShadow(view: TunnelView, context: DrawContext)
	abstract fun draw(view: TunnelView, context: DrawContext, background: Color)

	override fun toString(): String =
		when(this) {
			TUNNEL -> Translations.getString("element.tunnelViewFace.tunnel")
			ARROW -> Translations.getString("element.tunnelViewFace.arrow")
		}
}