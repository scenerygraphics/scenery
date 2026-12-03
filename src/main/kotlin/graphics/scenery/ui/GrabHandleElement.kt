package graphics.scenery.ui

import graphics.scenery.Box
import graphics.scenery.Camera
import graphics.scenery.Mesh
import graphics.scenery.Node
import graphics.scenery.OrientedBoundingBox
import graphics.scenery.Scene
import graphics.scenery.controls.CursorTool
import graphics.scenery.controls.OpenXRHMD
import graphics.scenery.controls.TrackerRole
import graphics.scenery.controls.behaviours.Grabable
import graphics.scenery.controls.behaviours.Touchable
import graphics.scenery.controls.behaviours.VRGrab
import graphics.scenery.controls.behaviours.VRTouch
import graphics.scenery.utils.extensions.plus
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.atan2

/** A grabbable handle to which other UI elements can be parented to. [VRGrab.createAndSet] and [VRTouch.createAndSet]
 * need to be called externally, once for all elements in the scene. */
open class GrabHandleElement(
    val handle: Box = Box(Vector3f(0.2f, 0.02f, 0.02f)),
    scene: Scene,
    private val hmd: OpenXRHMD,
    cursor: CursorTool,
    private val camera: Camera?,
    /** When positioning the menu, use the position provided by this callback. */
    var spawnPosition: (() -> Vector3f)?
) : Mesh("GrabHandle") {
    private val handleBaseColor = Vector3f(0.6f, 0.6f, 1.0f)
    private val handleTouchColor = Vector3f(0.5f, 0.5f, 1.0f)
    private val handleGrabColor = Vector3f(0.4f, 0.4f, 1.0f)

    var isGrabbing = false
        private set

    init {
        logger.debug("Running GrabHandle init")
        handle.material().diffuse = handleBaseColor

        if (handle.boundingBox == null) {handle.generateBoundingBox()}
        scene.addChild(handle)
        this.boundingBox = handle.boundingBox

        handle.addAttribute(
            Touchable::class.java, Touchable(
                onTouch = { handle.material().diffuse = handleTouchColor },
                onRelease = { handle.material().diffuse = handleBaseColor },
                onHoldChangeDiffuseTo = null
            )
        )

        handle.addAttribute(Grabable::class.java, Grabable(lockRotation = false,
            onGrab = {
                logger.debug("Started grabbing handle")
                isGrabbing = true
                handle.material().diffuse = handleGrabColor
            },
            onDrag = { node ->
                lockToYaw(node)
            },
            onRelease = {
                handle.material().diffuse = handleBaseColor
                isGrabbing = false
            }
        ))

        // If no position callback was given, use the default
        if (spawnPosition == null) {
            spawnPosition = {
                headWorldPos().add(headYaw().transform(Vector3f(-0.1f, -.3f, -.35f)))
            }
        }
    }

    fun getHandlePosition(): Vector3f {
        return Vector3f(handle.spatial().position)
    }

    fun setHandlePosition(pos: Vector3f) {
        handle.spatial().position = pos
    }

    /** Apply a small delta to the handle position. */
    fun nudgeHandlePosition(delta: Vector3f) {
        handle.spatial().position += delta
    }


    /** Head position in world space */
    private fun headWorldPos(): Vector3f {
        camera?.let {
            return Vector3f(it.spatial().position).add(hmd.getPosition())
        }
        return Vector3f()
    }

    /** Keep only the twist around Y (swing-twist decomposition), so the menu always stays upright. */
    private fun lockToYaw(node: Node) = node.ifSpatial {
        val yaw = Quaternionf(0f, rotation.y, 0f, rotation.w)
        // Degenerate case: pure 180° flip around a horizontal axis, keep the old rotation
        if (yaw.lengthSquared() > 1e-6f) {
            rotation = yaw.normalize()
            needsUpdate = true
        }
    }

    /** Rotation around Y matching where the user is looking horizontally. */
    private fun headYaw(): Quaternionf {
        val fwd = hmd.getOrientation().conjugate().transform(Vector3f(0f, 0f, -1f))
        if (fwd.lengthSquared() < 1e-6f) return Quaternionf()
        return Quaternionf().rotationY(atan2(-fwd.x, -fwd.z))
    }

    fun faceHmd(node: Node = handle) {
        node.ifSpatial {
            val dir = headWorldPos().sub(position).mul(1f, 0f, 1f)
            if (dir.lengthSquared() > 1e-6f) {
                rotation = Quaternionf().rotationY(atan2(dir.x, dir.z))
                needsUpdate = true
            }
        }
    }

    /** World-space distance from [worldPos] to [bb], where [bb] is in [node]'s local space. Handles scale/rotation. */
    fun distanceToBox(node: Node, bb: OrientedBoundingBox?, worldPos: Vector3f): Float {
        if (bb == null) return Float.MAX_VALUE
        val world = Matrix4f(node.spatialOrNull()?.world ?: return Float.MAX_VALUE)
        val local = Matrix4f(world).invert().transformPosition(Vector3f(worldPos))
        local.set(
            local.x.coerceIn(bb.min.x, bb.max.x),
            local.y.coerceIn(bb.min.y, bb.max.y),
            local.z.coerceIn(bb.min.z, bb.max.z)
        )
        return world.transformPosition(local).distance(worldPos)
    }

    /** True if [worldPos] is within [threshold] meters of the handle. */
    open fun isCursorNear(worldPos: Vector3f, threshold: Float = 0.03f): Boolean {
        if (isGrabbing) return true
        return distanceToBox(handle, handle.boundingBox, worldPos) < threshold
    }
}
