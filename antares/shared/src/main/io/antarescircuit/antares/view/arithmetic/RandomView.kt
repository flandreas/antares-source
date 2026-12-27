package io.antarescircuit.antares.view.arithmetic

import io.antarescircuit.antares.model.arithmetic.Random
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.view.gate.BoxGateView
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType

/** A view representation of a [Random].*/
class RandomView(
	styleProvider: StyleProvider = DrawStyleModule.styleProvider,
	model: Random = Random()
) : BoxGateView<Random>(styleProvider, "", model) {

	companion object {
		private const val DICE_SIZE = 18
		private const val DOT_SIZE_HALF = 2
	}

	init {
		initExternalLabel(Direction.NORTH)
		modelExchanged(null)
	}

    override val relativeExternalLabelLocation: Point2D get() = Point2D(bounds.centerX, bounds.minY - LABEL_DIST)

	/** Shows internal state only, which is hidden at speeds that hide the state of nets. */
	override val showsStateAtAnySpeed: Boolean get() = false

	override fun modelExchanged(oldModel: Random?) {
		super.modelExchanged(oldModel)
		addPortView(createInputPortView(model.getInput()))
		addPortView(createOutputPortView(model.getOutput()))
        updateLayout()
        if (isHorizontallyMirrored) mirrorHorizontally(location.x)
        if (isVerticallyMirrored) mirrorVertically(location.y)
    }

    override fun mirrorHorizontally(x: Double) {
        super.mirrorHorizontally(x)
        updateGeometry()
    }

	/** ---- UI properties */

	var bitWidth: BitWidth
		get() = model.bitWidth
		set(value) {
			if (value != bitWidth) {
				model.bitWidth = value
			}
		}

	/** [BoxGateView] */

	override fun drawImpl(context: DrawContext) {
		val oldColor = context.g.color
		super.drawImpl(context)

		context.g.color = getApplicableForegroundColor(context)
		context.g.stroke = styleProvider.getStyle(StyleType.ANNOTATION).stroke

        context.translated(bounds.centerX - DICE_SIZE / 2, - bounds.height / 3) {
			drawDice(context)
		}

		context.g.color = oldColor
	}

	/** Draws a dice symbol with the upper-left corner at relative position 0,0.*/
	private fun drawDice(context: DrawContext) {
		context.g.drawRoundRect(0, 0, DICE_SIZE, DICE_SIZE, 5, 5)
		context.g.fillOval(0.5 * DICE_SIZE - DOT_SIZE_HALF, 0.5 * DICE_SIZE - DOT_SIZE_HALF, 2.0 * DOT_SIZE_HALF, 2.0 * DOT_SIZE_HALF)
		context.g.fillOval(0.25 * DICE_SIZE - DOT_SIZE_HALF, 0.75 * DICE_SIZE - DOT_SIZE_HALF, 2.0 * DOT_SIZE_HALF, 2.0 * DOT_SIZE_HALF)
		context.g.fillOval(0.75 * DICE_SIZE - DOT_SIZE_HALF, 0.25 * DICE_SIZE - DOT_SIZE_HALF, 2.0 * DOT_SIZE_HALF, 2.0 * DOT_SIZE_HALF)
	}
}