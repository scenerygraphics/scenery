package graphics.scenery.ui

import graphics.scenery.controls.behaviours.Pressable
import graphics.scenery.controls.behaviours.SimplePressable
import graphics.scenery.controls.behaviours.Touchable
import org.joml.Vector3f
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** A button with text field for VR interaction.
 * @param command is executed when the user interacts with the button.
 * @param defaultColor default color of the button
 * @param pressedColor color after being pressed
 * @param touchingColor optional color input for touch feedback
 * @param byTouch allows the button to be pressed by simply touching it. If this is set to false, the user needs to press Grab.
 * @param stayPressed whether the button should stay pressed after being triggered
 * @param depressDelay how long to wait until the button becomes depressed again, in millisecond (if stayPressed is false)
 * @author Jan Tiemann
 * @author Samuel Pantze
 */
open class Button(
    text: String,
    height: Float = 1f,
    command: () -> Unit,
    val byTouch: Boolean = false,
    var stayPressed: Boolean = false,
    val depressDelay: Int = 0,
    var defaultColor: Vector3f = Vector3f(1f),
    var pressedColor: Vector3f = Vector3f(0.4f),
    var touchingColor: Vector3f = Vector3f(0.7f),
    textInFront: Boolean = false,
    grabable: Boolean = true
) :
    TextBox(text, height = height, textInFront = textInFront, grabable = grabable) {
    /** Flag that determines whether the button is ready to be released from depressDelay. */
    private var depressReady = true

    /** Flag that determines whether we are currently touching the button. If yes, we don't want to release from depressDelay yet. */
    protected var isTouching = false

    /** Marks the time when the user first touched the button. */
    protected var enteredTouchTime = System.currentTimeMillis()

    var enabled: AtomicBoolean = AtomicBoolean(true)

    /** only visually */
    open var pressed: Boolean = false
        set(value) {
            field = value
            if (value) {
                this.spatial {
                    scale.z = 0.5f
                    position.z = -0.25f
                    needsUpdate = true
                }
                box.changeColorWithTouchable(pressedColor)
                // Release the button after a while if it's not supposed to stay pressed
                if (!stayPressed) {
                    depressReady = false
                    thread {
                        Thread.sleep(depressDelay.toLong())
                        depressReady = true
                        release()
                    }
                }
            } else {
                this.spatial {
                    scale.z = 1f
                    position.z = 0f
                    needsUpdate = true
                }
                box.changeColorWithTouchable(defaultColor)
            }
        }

    init {
        box.addAttribute(Touchable::class.java, Touchable(
            onTouch = {
                enteredTouchTime = System.currentTimeMillis()
                box.changeColorWithTouchable(touchingColor)
                this.spatial {
                    scale.z = 0.9f
                    position.z = -0.05f
                    needsUpdate = true
                }
            },
            onHold = {
                // this prevents immediate on/off switching
                val timeSinceTouch = System.currentTimeMillis() - enteredTouchTime
                val availableForTouch = byTouch && !isTouching && !pressed && enabled.get()
                if (availableForTouch && timeSinceTouch > 30) {
                    command()
                    isTouching = true
                    pressed = true
                }
            },
            onRelease = {
                isTouching = false
                if (!stayPressed) {
                    release()
                }
                box.changeColorWithTouchable(if (pressed) pressedColor else defaultColor)
            },
            onHoldChangeDiffuseTo = null
        ))
        box.addAttribute(
            Pressable::class.java, SimplePressable(
                onPress = { _, _ ->
                    if (!byTouch && !pressed && enabled.get()) {
                        command()
                        pressed = true
                    }
                },
                onRelease = { _, _ ->
                    if (!byTouch && enabled.get()) {
                        pressed = false || stayPressed
                    }
                }
            ))

        box.material().diffuse = defaultColor

    }

    /** Releases the button if it was pressed, but only if the depressDelay allows us to release it. */
    fun release(force: Boolean = false) {
        if (depressReady && !isTouching || force) {
            pressed = false
        }
    }
}
