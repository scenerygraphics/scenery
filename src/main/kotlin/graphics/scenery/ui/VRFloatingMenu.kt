package graphics.scenery.ui

import graphics.scenery.Box
import graphics.scenery.Camera
import graphics.scenery.Scene
import graphics.scenery.controls.CursorTool
import graphics.scenery.controls.OpenXRHMD
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * Floating VR menu with a grab handle at the bottom. Extension of [VRButtonMenu]
 * */
class VRFloatingMenu(
    /** Scale applied to every column when it is attached to the parent. */
    columnScale: Float = 0.04f,
    /** Gap between the top of the grab handle and the bottom of the menu. */
    positionOffset: Vector3f = Vector3f(0f, 0.02f, 0f),

    defaultColor: Vector3f = Vector3f(0.8f),
    defaultPressedColor: Vector3f = Vector3f(0.95f, 0.35f, 0.25f),
    defaultTouchingColor: Vector3f = Vector3f(0.8f, 0.71f, 0.71f),
    debug: Boolean = false,
    grabHandle: Box = Box(Vector3f(0.2f, 0.02f, 0.02f)),
    scene: Scene,
    hmd: OpenXRHMD,
    cursor: CursorTool,
    camera: Camera?,
    /** When positioning the menu, use the position provided by this callback. */
    spawnPosition: (() -> Vector3f)?
) : VRButtonMenu(
    grabHandle, columnScale,
    Vector3f(positionOffset).add(0f, grabHandle.sizes.y / 2f, 0f),
    Quaternionf(),
    defaultColor, defaultPressedColor, defaultTouchingColor, debug,
    Gui3DElement.Anchor.Bottom, true
) {
    val grabber = GrabHandleElement(grabHandle, scene, hmd, cursor, camera, spawnPosition)

    /** Places the menu next to the user */
    override fun onVisibilityChanged(visible: Boolean) {
        if (!visible) return
        // Regenerate this column's bounding box to be safe
        generateBoundingBox()
        grabber.handle.spatial {
            position = grabber.spawnPosition?.invoke() ?: Vector3f()
            needsUpdate = true
        }
        grabber.faceHmd()
    }

    /** True if [worldPos] is within [threshold] meters of the handle or the current column. */
    fun isCursorNear(worldPos: Vector3f, threshold: Float = 0.03f): Boolean {
        if (!isMenuVisible) return false
        if (grabber.isGrabbing) return true
        val col = currentColumn()
        return grabber.distanceToBox(grabber.handle, grabber.boundingBox, worldPos) < threshold ||
            grabber.distanceToBox(col, boundingBox, worldPos) < threshold
    }
}
