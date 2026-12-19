package io.antarescircuit.antares.view.port

import io.antarescircuit.jabbah.edit.Look
import io.antarescircuit.jabbah.base.geom.*
import io.antarescircuit.jabbah.base.geom.Direction.*
import io.antarescircuit.jabbah.draw.DrawContext
import io.antarescircuit.jabbah.draw.Drawable
import io.antarescircuit.jabbah.draw.drawable.Transparent
import io.antarescircuit.jabbah.draw.drawable.TransparentImpl
import io.antarescircuit.jabbah.draw.module.DrawModule
import io.antarescircuit.jabbah.draw.style.DrawStyleModule
import io.antarescircuit.jabbah.draw.style.StyleProvider
import io.antarescircuit.jabbah.draw.style.StyleType
import io.antarescircuit.jabbah.draw.style.Theme
import io.antarescircuit.jabbah.draw.style.Themes
import io.antarescircuit.antares.view.style.AntaresTheme
import io.antarescircuit.jabbah.edit.model.text.HorizontalAlignment
import io.antarescircuit.jabbah.edit.model.text.HorizontalAlignment.*
import io.antarescircuit.jabbah.edit.model.text.Label
import io.antarescircuit.jabbah.edit.model.text.RotationDisplayStrategy
import io.antarescircuit.jabbah.edit.model.text.VerticalAlignment
import io.antarescircuit.jabbah.graph.container.InternalLabelOrientation
import io.antarescircuit.jabbah.graph.model.Port
import io.antarescircuit.jabbah.graph.model.PortType
import io.antarescircuit.jabbah.graph.view.port.PortView
import io.antarescircuit.jabbah.graph.view.port.AbstractPortView
import io.antarescircuit.jabbah.graph.view.port.PortLabelPosition
import io.antarescircuit.jabbah.graph.view.style.GraphStyleType
import io.antarescircuit.jabbah.graph.view.style.GraphTheme

/**
 * @param T the type of signal
 */
abstract class AbstractAntaresPortView<T: Any>(
	protected val styleProvider: StyleProvider = DrawStyleModule.styleProvider,
	port: Port<T>,
	x: Int = 0,
	y: Int = 0,
	direction: Direction = EAST,
	portLabelPosition: PortLabelPosition = PortLabelPosition.INTERNAL,
	internalLabelOrientation: InternalLabelOrientation = InternalLabelOrientation.Horizontal,
	length: Int,
	customUnconnectedLength: Int? = null,
	private val horizontalExternalLabel: Boolean = false,
	externalPortLabelDistance: ExternalPortLabelDistance = ExternalPortLabelDistance.Small
	) : AbstractPortView<T>(port, x, y, direction, portLabelPosition, internalLabelOrientation, length) {

	companion object {
		const val LENGTH: Int = 2 * Look.SCALE
		private const val INT_BORDER_DIST = 5
		const val LOGIC_SIZE = (2 * Look.SCALE / 1.7f).toInt()
		private const val SMALL_EXT_BORDER_DIST = 4
		private const val LARGE_EXT_BORDER_DIST = SMALL_EXT_BORDER_DIST + LOGIC_SIZE
		const val INTERNAL_ANNOTATION_SIZE = (LOGIC_SIZE * 1.25).toInt()
	}

	protected val externalAnnotationSize: Int get() = if (hasExternalAnnotation) LOGIC_SIZE else 0

	var externalPortLabelDistance: ExternalPortLabelDistance = externalPortLabelDistance
		set(value) {
			if (field != value) {
				invalidate()
				field = value
				buildPortLabel()
				invalidate()
				validate()
			}
		}

	protected var portLabel: Label? = null
		private set

	init {
		buildPortLabel()
	}

	/** ---- [PortView] interface */

	override val customUnconnectedLength: Int? = customUnconnectedLength

	override fun prepareConnectionDrawContext(context: DrawContext) {
		setupColor(context)
		setupStroke(context)
	}

	override val minSegmentLength: Int get() = LENGTH

	/** ---- [Transparent] interface */

	protected val transparent = TransparentImpl(this)

	override var transparency: Int
		get() = transparent.transparency
		set(value) {
			transparent.transparency = value
		}

	/** ---- [Drawable] */

	override val boundingBox: RectangularShape
		get() {
			val bbox: Rectangle2D = if (portLabel != null) {
				val lb = portLabel!!.boundingBox
				Rectangle2D(locationX + lb.x, locationY + lb.y, lb.width, lb.height)
			} else {
				Rectangle2D(locationX, locationY, 0.0, 0.0)
			}
			bbox.add(Rectangle2D(location.xInt, location.yInt, 0, 0))

			bbox.add(location.toRect(1.0))
			bbox.add(connectionPoint.toRect(1.0))
			return bbox
		}

	override fun contains(x: Double, y: Double): Boolean = boundingBox.contains(x, y)

	override fun draw(context: DrawContext) {
		drawBelowOwner(context)
		drawAboveOwner(context)
	}

	protected abstract fun setupColor(context: DrawContext)

	protected abstract fun setupStroke(context: DrawContext)

	protected open fun drawAboveOwnerImpl(context: DrawContext) {}

	protected open fun drawAccess(context: DrawContext) {
		val connPoint = connectionPoint
		context.g.drawLine(locationX.toInt(), locationY.toInt(), connPoint.x.toInt(), connPoint.y.toInt())
	}

	override fun drawAboveOwner(context: DrawContext) {
		val origColor = context.g.color

		setupColor(context)

		context.translated(locationX, locationY) { c ->
			drawAboveOwnerImpl(c)
			portLabel?.let {
				c.g.color = transparent.applyTo(if (portLabelPosition == PortLabelPosition.EXTERNAL) {
					c.choose(styleProvider.getStyle(GraphStyleType.EDGE).color).textColor
				} else {
					val figure = c.styleColor(styleProvider.getStyle(StyleType.FIGURE).color)
					val soft = (Themes.get<Theme>() as? AntaresTheme)?.softPinLabels != false
					c.choose(if (soft) figure.deriveTextTowardsBackgroundColor() else figure).textColor
				})
				portLabel?.draw(c)
			}
		}

		DrawModule.drawDebugBoundingBox(this, context.g, DrawModule.DEBUG_BBOX_COLOR_SECONDARY)
		context.g.color = origColor
	}

	override fun drawBelowOwner(context: DrawContext) {
		val origColor = context.g.color
		drawAccess(context)
		context.g.color = origColor
	}

	/** ---- [AbstractPortView] */

	override fun modelChanged() {
		buildPortLabel()
		updateLength()
		super.modelChanged()
	}

	/** ---- [AbstractAntaresPortView] */

	/** Determines whether this [DigitalPortView] has an internal input annotation to be drawn.*/
	protected open val hasInternalInputAnnotation: Boolean get() = false

	/** Determines whether this [DigitalPortView] has an internal output annotation to be drawn.*/
	protected open val hasInternalOutputAnnotation: Boolean get() = false

	protected open val hasExternalAnnotation: Boolean get() = false

	protected val centerExternalLabel: Boolean get() = port.isConnected && (connectionGeometry?.edgeViewWidth ?: 1) > Look.EXT_PIN_FONT.size

	fun drawPossibleCoincidenceWarning(context: DrawContext) {
		if (coincidenceWarning) {
			context.g.color = context.chooseForeground(Themes.get<GraphTheme>().error.foregroundColor)
			context.g.fillCircle(
				locationX + length * direction.dx * 0.8,
				locationY + length * direction.dy * 0.8,
				length * 0.2
			)
		}
	}

	protected fun buildPortLabel() {
		portLabel = when (portLabelPosition) {
			PortLabelPosition.INTERNAL -> buildInternalLabel(port)
			PortLabelPosition.EXTERNAL -> buildExternalLabel(port)
			PortLabelPosition.HIDE -> null
		}
	}

	private fun buildInternalLabel(port: Port<T>): Label {
		val rotation = when (internalLabelOrientation) {
			InternalLabelOrientation.Horizontal -> Rotation.R0
			InternalLabelOrientation.Aligned -> getLabelRotation()
		}
		return Label(
			horizontalAlignment = getInternalLabelHorizontalAlignment(direction),
			verticalAlignment = getInternalLabelVerticalAlignment(direction),
			font = Look.INT_PIN_FONT,
			text = port.name,
			location = getInternalLabelLocation(direction),
			rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
			rotation = rotation,
			ownerRotation = ownerRotation)
	}

	private fun buildExternalLabel(port: Port<T>): Label {
		return Label(
			horizontalAlignment = getExternalLabelHorizontalAlignment(direction),
			verticalAlignment = getExternalLabelVerticalAlignment(),
			font = Look.EXT_PIN_FONT,
			text = port.name,
			location = getExternalLabelLocation(direction),
			rotationDisplayStrategy = RotationDisplayStrategy.ROTATE_HALF,
			rotation = getLabelRotation(),
			ownerRotation = ownerRotation)
	}

	private fun getLabelRotation(): Rotation =
		if (horizontalExternalLabel) {
			Rotation.R0
		} else {
			when (direction) {
				NORTH -> Rotation.R90
				SOUTH -> Rotation.R90
				else -> Rotation.R0
			}
		}

	private fun getInternalLabelHorizontalAlignment(direction: Direction): HorizontalAlignment =
		when (internalLabelOrientation) {
			InternalLabelOrientation.Horizontal -> when (direction) {
				WEST -> LEFT
				EAST -> RIGHT
				NORTH, SOUTH -> CENTER
			}
			InternalLabelOrientation.Aligned -> when (direction) {
				WEST -> LEFT
				EAST -> RIGHT
				NORTH -> RIGHT
				SOUTH -> LEFT
			}
		}

	private fun getExternalLabelHorizontalAlignment(direction: Direction): HorizontalAlignment =
		if (horizontalExternalLabel) {
			RIGHT
		} else {
			when (direction) {
				WEST -> RIGHT
				EAST -> LEFT
				NORTH -> LEFT
				SOUTH -> RIGHT
			}
		}

	private fun getInternalLabelVerticalAlignment(direction: Direction): VerticalAlignment =
		when (internalLabelOrientation) {
			InternalLabelOrientation.Horizontal -> when (direction) {
				WEST -> VerticalAlignment.CENTER
				EAST -> VerticalAlignment.CENTER
				NORTH -> VerticalAlignment.TOP
				SOUTH -> VerticalAlignment.BOTTOM
			}
			InternalLabelOrientation.Aligned -> when (direction) {
				WEST -> VerticalAlignment.CENTER
				EAST -> VerticalAlignment.CENTER
				NORTH -> VerticalAlignment.CENTER
				SOUTH -> VerticalAlignment.CENTER
			}
		}

	private fun getExternalLabelVerticalAlignment(): VerticalAlignment {
		if (horizontalExternalLabel) {
			when (direction) {
				NORTH -> return VerticalAlignment.BOTTOM
				SOUTH -> return VerticalAlignment.TOP
				else -> {}
			}
		}
		return if (centerExternalLabel)
			VerticalAlignment.CENTER
		else
			VerticalAlignment.BOTTOM
	}

	private fun getInternalLabelLocation(direction: Direction): Point2D {
		val ia = when (port.portType) {
			PortType.INOUT -> 0
			PortType.INPUT -> if (hasInternalInputAnnotation) INTERNAL_ANNOTATION_SIZE else 0
			PortType.OUTPUT -> if (hasInternalOutputAnnotation) INTERNAL_ANNOTATION_SIZE else 0
		}

		return when (direction) {
			WEST -> Point2D(INT_BORDER_DIST + ia, 0)
			EAST -> Point2D(-INT_BORDER_DIST - ia, 0)
			NORTH -> Point2D(0, INT_BORDER_DIST + ia)
			SOUTH -> Point2D(0, -INT_BORDER_DIST - ia)
		}
	}

	private fun getExternalLabelLocation(direction: Direction): Point2D {
		val ea = externalAnnotationSize
		var dist = when (externalPortLabelDistance) {
			ExternalPortLabelDistance.None -> 0
			ExternalPortLabelDistance.Small -> SMALL_EXT_BORDER_DIST
			ExternalPortLabelDistance.Large -> LARGE_EXT_BORDER_DIST
		}
		connectionGeometry?.distance?.let {
			dist += it
		}
		return when (direction) {
			WEST -> Point2D(-dist - ea, -1)
			EAST -> Point2D(dist + ea, -1)
			NORTH -> if (horizontalExternalLabel) {
				Point2D(-3, -dist - ea)
			} else {
				Point2D(0, -dist - ea)
			}
			SOUTH -> if (horizontalExternalLabel) {
				Point2D(-3, dist + ea)
			} else {
				Point2D(0, dist + ea)
			}
		}
	}
}