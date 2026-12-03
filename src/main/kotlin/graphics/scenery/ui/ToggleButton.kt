package graphics.scenery.ui

import graphics.scenery.controls.behaviours.Pressable
import graphics.scenery.controls.behaviours.SimplePressable
import graphics.scenery.controls.behaviours.Touchable
import org.joml.Vector3f

/** A toggleable button with text field for VR interaction.
 * @param textFalse shown when the button state is false
 * @param textTrue shown when the button state is true
 * @param command is executed when the user interacts with the button. Executes both on toggle on and toggle off.
 * Passes the new state to the lambda.
 * @param defaultColor default color of the button
 * @param pressedColor color after being pressed
 * @param touchingColor optional color input for touch feedback
 * @param byTouch allows the button to be pressed by simply touching it. If this is set to false, the user needs to press Grab.
 * @param default starting state of the button
 * @author Jan Tiemann
 * @author Samuel Pantze
 */
class ToggleButton(
    private val textFalse: String,
    private val textTrue: String,
    height: Float = 1f,
    command: (Boolean) -> Unit,
    byTouch: Boolean = false,
    defaultColor: Vector3f = Vector3f(1f),
    pressedColor: Vector3f = Vector3f(0.4f),
    touchingColor: Vector3f = Vector3f(0.7f),
    val default: Boolean = false,
    textInFront: Boolean = false,
    grabable: Boolean = true
) : Button(
    if (default) textTrue else textFalse,
    height,
    {},
    byTouch,
    defaultColor = defaultColor,
    pressedColor = pressedColor,
    touchingColor = touchingColor,
    textInFront = textInFront,
    grabable = grabable
) {
    override var pressed: Boolean = default
        set(value) {
            field = value
            if (value) {
                this.spatial {
                    scale.z = 0.7f
                    position.z = -0.15f
                    needsUpdate = true
                }
                text = textTrue
                box.changeColorWithTouchable(this.pressedColor)

            } else {
                this.spatial {
                    scale.z = 1f
                    position.z = 0f
                    needsUpdate = true
                }
                text = textFalse
                box.changeColorWithTouchable(this.defaultColor)
            }
        }

    init {
        box.addAttribute(
            Touchable::class.java, Touchable(
                onTouch = {
                    enteredTouchTime = System.currentTimeMillis()
                    box.changeColorWithTouchable(this.touchingColor)
                    this.spatial {
                        scale.z = 0.5f
                        position.z = -0.25f
                        needsUpdate = true
                    }
                },
                onHold = {
                    // this prevents immediate on/off switching
                    val timeSinceTouch = System.currentTimeMillis() - enteredTouchTime
                    val availableForTouch = byTouch && !isTouching && enabled.get()
                    if (availableForTouch && timeSinceTouch > 50) {
                        isTouching = true
                        pressed = !pressed
                        enteredTouchTime = System.currentTimeMillis()
                        command(pressed)
                    }
                },
                onRelease = {
                    isTouching = false
                    box.changeColorWithTouchable(if (pressed) pressedColor else defaultColor)
                },
                onHoldChangeDiffuseTo = null
            )
        )
        box.addAttribute(
            Pressable::class.java, SimplePressable(
                onPress = { _, _ ->
                    if (!byTouch && enabled.get()) {
                        pressed = !pressed
                        command(pressed)
                    }
                }
            ))

        box.material().diffuse = if (default) this.pressedColor else this.defaultColor
    }
}
