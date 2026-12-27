package io.antarescircuit.antares.view.arithmetic

import io.antarescircuit.antares.model.arithmetic.BitExtender
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.jabbah.graph.view.OrientableRectangularVerticeView
import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.antares.view.port.AbstractAntaresPortView.Companion.LENGTH
import io.antarescircuit.antares.view.port.DigitalPortView
import io.antarescircuit.jabbah.base.System
import io.antarescircuit.jabbah.base.geom.Direction
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.DropShadow
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider

class BitExtenderView(
	styleProvider: StyleProvider = DrawStyleModule.styleProvider,
	model: BitExtender = BitExtender()
) : OrientableRectangularVerticeView<BitExtender>(styleProvider, model)
{

	companion object {

		private const val SIZE = 4 * Look.SCALE

		const val INPUT_BIT_WIDTH_BASE_KEY = "element.property.inputBitWidth"
		const val OUTPUT_BIT_WIDTH_BASE_KEY = "element.property.outputBitWidth"

		private val SHAPE = System.createPath()
			.moveTo(0.0, h(-1))
			.lineTo(w(2.5), h(-1))
			.lineTo(SIZE.toDouble(), h(-2))
			.lineTo(SIZE.toDouble(), h(2))
			.lineTo(w(2.5), h(1))
			.lineTo(0.0, h(1))
			.close()
	}

    private val shape = SHAPE.clone()

    override fun mirrorHorizontally(x: Double) {
        super.mirrorHorizontally(x)
        shape.mirrorHorizontally(SIZE / 2.0)
    }

    init {
		modelExchanged(null)
		setBounds(getInput().unconnectedLength, -SIZE / 2, SIZE, SIZE)
	}

	/** Shows internal state only, which is hidden at speeds that hide the state of nets. */
	override val showsStateAtAnySpeed: Boolean get() = false

	override fun modelExchanged(oldModel: BitExtender?) {
		super.modelExchanged(oldModel)
		addPortView(DigitalPortView(
			styleProvider,
			model.getInput(),
			x = LENGTH,
			y = 0,
			direction = Direction.WEST))
		addPortView(DigitalPortView(
			styleProvider,
			model.getOutput(),
			x = LENGTH + SIZE,
			y = 0,
			direction = Direction.EAST))
        mirrorNewPortViews()
	}

	/** ---- UI properties */

	@Suppress("MemberVisibilityCanBePrivate")
	var inputBitWidth: BitWidth
		get() = model.inputBitWidth
		set(value) {
			if (value != inputBitWidth) {
				invalidate()
				model.inputBitWidth = value
				invalidate()
				validate()
			}
		}

	@Suppress("MemberVisibilityCanBePrivate")
	var outputBitWidth: BitWidth
		get() = model.outputBitWidth
		set(value) {
			if (value != outputBitWidth) {
				invalidate()
				model.outputBitWidth = value
				invalidate()
				validate()
			}
		}

	override fun drawImpl(context: DrawContext) {
		super.drawImpl(context)
		drawShadow(context)
		drawShape(context)
	}

	private fun drawShadow(context: DrawContext) {
		if (shadow) {
			DropShadow.draw(context, transparency) {
                context.translated(x, 0.0) { it.g.fill(shape) }
			}
		}
	}

	private fun drawShape(context: DrawContext) {
        context.translated(x, 0.0) {
			it.g.color = getApplicableBackgroundColor(it)
            it.g.fill(shape)
			it.g.color = getApplicableForegroundColor(it)
			it.g.stroke = stroke
            it.g.draw(shape)
		}
	}
}