package io.antarescircuit.jabbah.draw.view

import io.antarescircuit.jabbah.base.event.*
import io.antarescircuit.jabbah.base.geom.Point2D
import io.antarescircuit.jabbah.base.util.JsGlobal
import io.antarescircuit.jabbah.draw.graphics.addEventListenerHandle
import io.antarescircuit.jabbah.draw.graphics.removeEventListenerHandle
import org.w3c.dom.events.Event
import org.w3c.dom.events.EventTarget
import kotlin.js.JsAny
import kotlin.js.unsafeCast

internal class MouseEventJs(
    override val location: Point2D,
    private val canvas: Any,
    override val event: WebMouseEvent,
    private val pressed: Boolean = false
) : MouseEvent {

    override val type: MouseEventType = convertEventType()

    override val source: Any get() = canvas

    override val button: Button get() = convertButton()

    override val clickCount: Int get() = event.detail.coerceAtLeast(1)

    override val modifiers: Int get() = convertModifiers()

    override val wheelRotation: Point2D
        get() = if (event.type == "wheel") {
            val wheel = event.unsafeCast<WebWheelEvent>()
            Point2D(-wheel.deltaX.toInt(), -wheel.deltaY.toInt())
        } else Point2D.ZERO

    override val x: Int get() = location.xInt

    override val y: Int get() = location.yInt

    override fun consumeEvent() {
        event.preventDefault()
    }

    override fun isEventConsumed(): Boolean = event.defaultPrevented

    override val isLeftButtonDown: Boolean get() = button == Button.BUTTON1

    override val isMiddleButtonDown: Boolean get() = button == Button.BUTTON2

    override val isRightButtonDown: Boolean get() = button == Button.BUTTON3

    override fun toString(): String = "MouseEvent $type"

    private fun convertEventType(): MouseEventType =
        when (event.type) {
            "click" -> MouseEventType.CLICKED
            "mousedown" -> MouseEventType.PRESSED
            "mouseup" -> MouseEventType.RELEASED
            "mouseenter" -> MouseEventType.ENTERED
            "mouseleave" -> MouseEventType.EXITED
            "mousemove" -> if (pressed) MouseEventType.DRAGGED else MouseEventType.MOVED
            "wheel" -> MouseEventType.WHEEL_ROTATED
            else -> MouseEventType.UNKNOWN
        }

    private fun convertButton(): Button =
        when (event.button.toInt()) {
            0 -> Button.BUTTON1
            1 -> Button.BUTTON2
            2 -> Button.BUTTON3
            else -> Button.NONE
        }

    private fun convertModifiers(): Int {
        var modifiers = 0
        if (event.shiftKey) {
            modifiers = modifiers or Modifier.Shift.mask
        }
        if (event.ctrlKey) {
            modifiers = modifiers or Modifier.Ctrl.mask
        }
        if (event.metaKey) {
            modifiers = modifiers or Modifier.Meta.mask
        }
        if (event.altKey) {
            modifiers = modifiers or Modifier.Alt.mask
        }

        return modifiers
    }
}

internal open class ListenerBridge(
    private val target: EventTarget,
    types: List<String>,
    handler: (Event) -> Unit,
) {
    private val handles: List<Pair<String, JsAny>> = types.map { type ->
        type to addEventListenerHandle(target, type) { e -> JsGlobal.guard { handler(e) } }
    }

    fun detach() {
        handles.forEach { (type, handle) -> removeEventListenerHandle(target, type, handle) }
    }
}

internal class MouseEventBridge(
    target: EventTarget,
    private val windowToCanvas: (WebMouseEvent) -> Point2D,
    val listener: MouseListener,
    private val canvas: Any
) : ListenerBridge(target, listOf("mousedown", "mouseup", "click", "dblclick", "mouseleave"), { event ->
    val me = event.unsafeCast<WebMouseEvent>()
    val e = MouseEventJs(windowToCanvas.invoke(me), canvas, me)
    when (event.type) {
        "mousedown" -> listener.mousePressed(e)
        "mouseup" -> listener.mouseReleased(e)
        "click" -> listener.mouseClicked(e)
        "dblclick" -> listener.mouseClicked(e)
        "mouseleave" -> listener.mouseExited(e)
    }
})

internal class MouseMotionEventBridge(
    target: EventTarget,
    private val windowToCanvas: (WebMouseEvent) -> Point2D,
    val listener: MouseMotionListener,
    private val canvas: Any
) {
    private var pressed: Boolean = false
    private val bridge = ListenerBridge(target, listOf("mousedown", "mouseup", "mousemove")) { event ->
        val me = event.unsafeCast<WebMouseEvent>()
        val e = MouseEventJs(windowToCanvas.invoke(me), canvas, me, pressed)
        when (event.type) {
            "mousedown" -> pressed = true
            "mouseup" -> pressed = false
            "mousemove" -> {
                if (pressed) {
                    listener.mouseDragged(e)
                } else {
                    listener.mouseMoved(e)
                }
            }
        }
    }

    fun detach() = bridge.detach()
}

internal class MouseWheelEventBridge(
    target: EventTarget,
    private val windowToCanvas: (WebMouseEvent) -> Point2D,
    val listener: MouseWheelListener,
    private val canvas: Any
) : ListenerBridge(target, listOf("wheel"), { event ->
    val w3cEvent = event.unsafeCast<WebWheelEvent>()
    val e = MouseEventJs(windowToCanvas.invoke(w3cEvent), canvas, w3cEvent)
    listener.mouseWheelRotated(e)
})

private val keyboardEventKeyMap = mapOf<String, Int>(
    "arrowleft" to KeyEvent.VK_LEFT,
    "arrowright" to KeyEvent.VK_RIGHT,
    "arrowup" to KeyEvent.VK_UP,
    "arrowdown" to KeyEvent.VK_DOWN,
    "escape" to KeyEvent.VK_ESCAPE,
    "alt" to KeyEvent.VK_ALT,
    "shift" to KeyEvent.VK_SHIFT,
    "meta" to KeyEvent.VK_META,
    "control" to KeyEvent.VK_CTRL,
    "altgraph" to KeyEvent.VK_ALT_GRAPH,
    "enter" to KeyEvent.VK_ENTER,
    "delete" to KeyEvent.VK_DELETE,
    "backspace" to KeyEvent.VK_DELETE,
    " " to KeyEvent.VK_SPACE,
    "0" to KeyEvent.VK_0,
    "1" to KeyEvent.VK_1,
    "2" to KeyEvent.VK_2,
    "3" to KeyEvent.VK_3,
    "4" to KeyEvent.VK_4,
    "5" to KeyEvent.VK_5,
    "6" to KeyEvent.VK_6,
    "7" to KeyEvent.VK_7,
    "8" to KeyEvent.VK_8,
    "9" to KeyEvent.VK_9,
    "a" to KeyEvent.VK_A,
    "b" to KeyEvent.VK_B,
    "c" to KeyEvent.VK_C,
    "d" to KeyEvent.VK_D,
    "e" to KeyEvent.VK_E,
    "f" to KeyEvent.VK_F,
    "x" to KeyEvent.VK_X,
    "z" to KeyEvent.VK_Z,
)

internal class KeyEventJs(
    private val canvas: Any,
    override val event: WebKeyboardEvent
) : KeyEvent {

    override val type: KeyEventType get() = convertEventType()

    override val key: Int get() = keyboardEventKeyMap[event.key.lowercase()] ?: 0

    /**
     * The typed character like on the JVM: control characters for Enter, Escape, Backspace, Tab, Delete and Ctrl+letter,
     * and `\uFFFF` (undefined) for keys that type nothing, such as Shift (0 would be a NUL character).
     */
    override val keyChar: Char get() {
        val key = event.key
        if (key.length == 1) {
            val c = key[0]
            return if (event.ctrlKey && c.uppercaseChar() in 'A'..'Z') (c.uppercaseChar().code - 'A'.code + 1).toChar() else c
        }
        return when (key) {
            "Enter" -> '\n'
            "Escape" -> 27.toChar()
            "Backspace" -> 8.toChar()
            "Tab" -> '\t'
            "Delete" -> 127.toChar()
            else -> '\uFFFF'
        }
    }

    override val source: Any get() = canvas

    override val modifiers: Int get() = convertModifiers()

    override fun consumeEvent() {
        event.preventDefault()
    }

    override fun isEventConsumed(): Boolean = event.defaultPrevented

    private fun convertModifiers(): Int {
        var modifiers = 0
        if (event.shiftKey) {
            modifiers = modifiers or Modifier.Shift.mask
        }
        if (event.ctrlKey) {
            modifiers = modifiers or Modifier.Ctrl.mask
        }
        if (event.metaKey) {
            modifiers = modifiers or Modifier.Meta.mask
        }
        if (event.altKey) {
            modifiers = modifiers or Modifier.Alt.mask
        }

        return modifiers
    }

    private fun convertEventType(): KeyEventType {
        return when(event.type) {
            "keydown" -> KeyEventType.PRESSED
            "keyup" -> KeyEventType.RELEASED
            else -> KeyEventType.TYPED
        }
    }
}

internal class KeyEventBridge(
    target: EventTarget,
    val listener: KeyListener,
    val canvas: Any
) : ListenerBridge(target, listOf("keydown", "keyup"), { event ->
    val e = KeyEventJs(canvas, event.unsafeCast<WebKeyboardEvent>())
    when (e.type) {
        KeyEventType.TYPED -> listener.keyTyped(e)
        KeyEventType.PRESSED -> listener.keyPressed(e)
        KeyEventType.RELEASED -> listener.keyReleased(e)
        else -> {}
    }
})
