package io.antarescircuit.jabbah.graph.poster

import io.antarescircuit.jabbah.base.geom.Margin
import io.antarescircuit.jabbah.base.geom.Rectangle2D
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.graphics.Stroke
import io.antarescircuit.jabbah.draw.graphics.FontImpl
import io.antarescircuit.jabbah.draw.graphics.FontStyle
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.edit.model.rectangle.AbstractRectangularComponent
import io.antarescircuit.jabbah.edit.model.text.Label
import io.antarescircuit.jabbah.edit.model.text.VerticalAlignment
import io.antarescircuit.jabbah.graph.MetaGraph

class PosterElement(
    val metaGraph: MetaGraph,
    var zoom: Double = 1.0,
    private val drawBorder: Boolean,
    val margin: Margin
) : AbstractRectangularComponent(shape = Rectangle2D()) {

    companion object {
        private val MARGIN_STROKE = Stroke(0.1f)
        private val BORDER_STROKE = Stroke(0.3f)
        /** The title's font, in the circuit's units: a bit larger than the circuit's own texts. */
        private val FONT = FontImpl(style = FontStyle.BOLD.value, size = 16)

        /** The smallest title height on the page (millimeter), for small zooms. */
        private const val MIN_TITLE_SIZE = 3.5

        /** The space a title takes, as a factor of its font size. */
        private const val TITLE_LINE_HEIGHT = 1.4
    }

    /** The scale at which the title is drawn: the circuit's [zoom], but at least [MIN_TITLE_SIZE] high. */
    private fun titleScale(zoom: Double): Double = maxOf(zoom, MIN_TITLE_SIZE / FONT.size)

    /** The width of the title on the page at [zoom], which the element needs at least. */
    fun titleWidth(zoom: Double): Double = label.boundingBox.width * titleScale(zoom)

    /** The space needed for the title above the circuit, beyond the top [margin], at [zoom]. */
    fun extraTitleHeight(zoom: Double): Double = maxOf(0.0, FONT.size * TITLE_LINE_HEIGHT * titleScale(zoom) - margin.top)

    override val type: String get() = metaGraph.name

    private val label = Label(metaGraph.name, FONT, verticalAlignment = VerticalAlignment.TOP)

    init {
        filled = false
    }

    override fun draw(context: DrawContext) {
        // This would draw the border, which was already made smaller by the PosterPacker
        if (drawBorder) {
            drawStroke(context, shapeToDraw, foregroundColor, BORDER_STROKE)
        }

        val bbox = metaGraph.graph.graphView.boundingBox
        val cX = minX + margin.left + (width - margin.horizontalSum) / 2.0
        val extra = extraTitleHeight(zoom)
        val cY = minY + margin.top + extra + (height - margin.verticalSum - extra) / 2.0

        context.g.translate(cX, cY)

        context.g.scale(zoom, zoom)
        context.g.translate(bbox.center.negate)

        context.modelClip = null
        metaGraph.graph.graphView.draw(context)

        context.g.translate(bbox.center)
        context.g.scale(1.0 / zoom, 1.0 / zoom)

        context.g.translate(-cX, -cY)

        context.g.color = style.color.foregroundColor
        val scale = titleScale(zoom)
        val top = Point2D(topCenter.x, topCenter.y + FONT.size * (TITLE_LINE_HEIGHT - 1) / 2 * scale)
        context.g.translate(top)
        context.g.scale(scale, scale)
        label.draw(context)
        context.g.scale(1.0 / scale, 1.0 / scale)
        context.g.translate(top.negate)

        // BEGIN Debug: Draw margin
        /*
        context.g.color = Color.RED
        context.g.stroke = MARGIN_STROKE
        context.g.drawRect(x + margin.left, y + margin.top, width - margin.horizontalSum, height - margin.verticalSum)
        */
        // END Debug
    }
}