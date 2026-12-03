package graphics.scenery.ui

import graphics.scenery.BoundingGrid
import graphics.scenery.Mesh
import graphics.scenery.Node
import graphics.scenery.OrientedBoundingBox
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * Manages a set of wrist-mounted menu columns on a VR controller, with support for cycling between them.
 * Columns can contain [Button]s directly or grouped inside [Row]s (or any other [Gui3DElement]).
 *
 * Usage:
 * ```
 *      val menu = MultiWristMenu(parentNode = leftVRController?.model!!)
 *      menu.addColumn("Tools")
 *      menu.addButton("Tools") { doSomething() }
 *      menu.addButton("Tools") { doSomethingElse() }
 *      menu.addRow("Tools", buttonA, buttonB, buttonC) // Define these buttons somewhere first
 *      // Somewhere in your controller input handling:
 *      menu.cycleNext()
 * ```
 * @param parentNode The node to attach this menu to (typically the VR controller model)
 * @param columnScale Allows scaling the menu down. A good default value is 0.05 for Quest 2 controllers
 * @param positionOffset Adjust this value to move the position relative to the controller
 * @param columnRotation menu rotation. Default value fits the left controller
 * @param defaultColor Base color of new buttons. Can be overwritten in [addButton]
 * @param defaultPressedColor Color when button is pressed. Can be overwritten in [addButton]
 * @param defaultTouchingColor Color when the button is touched. Can be overwritten in [addButton]
 * @author Samuel Pantze
 */
open class VRButtonMenu(
    /** The scene node to which all menu columns will be parented (e.g. a controller model node). */
    private val parentNode: Node,
    /** Scale applied to every column when it is attached to the parent. */
    private val columnScale: Float = 0.04f,
    /** Base position offset for the columns relative to the parent. The z-component is
     *  adjusted per-column based on its packed height; see [attachColumn]. */
    private val positionOffset: Vector3f = Vector3f(0.0f),
    /** Rotation applied to every column (matches the default wrist orientation). */
    private val columnRotation: Quaternionf = Quaternionf().rotationXYZ(0f, 0f, 0f),

    defaultColor: Vector3f = Vector3f(0.8f),
    defaultPressedColor: Vector3f = Vector3f(0.95f, 0.35f, 0.25f),
    defaultTouchingColor: Vector3f = Vector3f(0.8f, 0.71f, 0.71f),
    val debug: Boolean = false,
    val columnAnchor: Gui3DElement.Anchor = Gui3DElement.Anchor.Top,
    var toggleParentVisibility: Boolean = false
): Mesh() {

    /** Default resting color for buttons. */
    var defaultColor = defaultColor
        private set
    /** Default pressed color for buttons. */
    var defaultPressedColor = defaultPressedColor
        private set
    /** Default touch-hover color for buttons. */
    var defaultTouchingColor = defaultTouchingColor
        private set
    /** Ordered map: column name → its [Column] node.
     * Insertion order is preserved (LinkedHashMap), so cycling follows the order
     * in which [addColumn] was called. */
    private val columns: LinkedHashMap<String, Column> = linkedMapOf()

    /** Index into [columns.values] that points to the currently visible column. */
    private var currentIndex = 0

    var isMenuVisible = false
        set(value) {
            field = value
            if (toggleParentVisibility) {
                parentNode.visible = value
            }
            columns.values.forEachIndexed { i, column ->
                // Only make the current column visible, hide the rest
                column.visible = value && i == currentIndex
            }
            onVisibilityChanged(value)
        }

    protected open fun onVisibilityChanged(visible: Boolean) {}

    /** Creates a new, empty [Column] and registers it under [name].
     * The column is immediately parented to [parentNode] and hidden.
     * Throws [IllegalArgumentException] if a column with that name already exists. */
    fun addColumn(name: String) {
        require(!columns.containsKey(name)) {
            "A column named \"$name\" already exists in this MultiWristMenu."
        }

        // Empty column; elements are added later via addButton / addRow / addElement.
        val column = Column(
            centerVertically = false,
            centerHorizontally = true,
            invertedYOrder = true,
            anchor = columnAnchor
        )
        column.name = name
        // hidden by default; only the "current" one is shown
        column.visible = false

        attachColumn(column)
        columns[name] = column
    }

    /** Returns the [Column] registered under [name], or null.
     * Useful when you need to manipulate a column directly (e.g. force a [pack] call
     * after bulk-adding elements outside of this class). */
    fun getColumn(name: String): Column? = columns[name]

    /** Returns the [Column] at a specific index.
     * Throws an [IllegalArgumentException] when the index is larger than the size of available columns. */
    fun getColumn(index: Int): Column {
        require(index < columns.size) {
            "The column index $index you're trying to access is out of bounds of size ${columns.size}."
        }
        return columns.values.toList()[index]
    }

    protected fun currentColumn(): Column = getColumn(currentIndex)

    /** Returns an unmodifiable view of all column names in insertion order. */
    fun columnNames(): List<String> = columns.keys.toList()

    /**
     * Creates a [Button] with the class-level color presets (or the optionally
     * supplied per-button colors) and appends it to the column named [columnName].
     * @param columnName   Target column (must have been created with [addColumn]).
     * @param label        The button's display text.
     * @param command      Action executed when the button is activated.
     * @param byTouch      If true the button fires on touch-hold; otherwise on press.
     * @param stayPressed  If true the button remains visually depressed until explicitly released.
     * @param depressDelay Milliseconds before the button visually returns to the unpressed state.
     * @param color        Resting color override (defaults to [defaultColor]).
     * @param pressedColor Pressed color override (defaults to [defaultPressedColor]).
     * @param touchingColor Touch-hover color override (defaults to [defaultTouchingColor]).
     * @return The newly created [Button], so you can store a reference if needed.
     */
    fun addButton(
        columnName: String,
        label: String,
        command: () -> Unit,
        byTouch: Boolean = false,
        stayPressed: Boolean = false,
        depressDelay: Int = 250,
        color: Vector3f = defaultColor,
        pressedColor: Vector3f = defaultPressedColor,
        touchingColor: Vector3f = defaultTouchingColor
    ): Button {
        val column = requireColumn(columnName)

        val button = Button(
            text = label, command = command, byTouch = byTouch, stayPressed = stayPressed, depressDelay = depressDelay,
            defaultColor = color, pressedColor = pressedColor, touchingColor = touchingColor, textInFront = true, grabable = false
        )
        column.addChild(button)
        column.onGeometryReady {
            column.pack()
            this.generateBoundingBox()
            alignColumn(column)
            if (debug) {
                val bb = BoundingGrid()
                bb.lineWidth = 3f
                bb.node = column
            }
        }
        return button
    }

    /**
     * Creates a [ToggleButton] with the class-level color presets (or the optionally
     * supplied per-button colors) and appends it to the column named [columnName].
     * @param columnName   Target column (must have been created with [addColumn]).
     * @param labelFalse   The button's display text if toggled off.
     * @param labelTrue    The button's display text if toggled on.
     * @param command      Action executed when the button is activated. Passes the new state to the lambda.
     * @param byTouch      If true the button fires on touch-hold; otherwise on press.
     * @param color        Resting color override (defaults to [defaultColor]).
     * @param pressedColor Pressed color override (defaults to [defaultPressedColor]).
     * @param touchingColor Touch-hover color override (defaults to [defaultTouchingColor]).
     * @param defaultState Default state of the button.
     * @return The newly created [ToggleButton], so you can store a reference if needed.
     */
    fun addToggleButton(
        columnName: String,
        labelFalse: String,
        labelTrue: String,
        command: (Boolean) -> Unit,
        byTouch: Boolean = false,
        color: Vector3f = defaultColor,
        pressedColor: Vector3f = defaultPressedColor,
        touchingColor: Vector3f = defaultTouchingColor,
        defaultState: Boolean = false
    ): ToggleButton {
        val column = requireColumn(columnName)

        val button = ToggleButton(labelFalse, labelTrue, command = command, byTouch = byTouch,
            defaultColor = color, pressedColor = pressedColor, touchingColor = touchingColor,
            default = defaultState, textInFront = true, grabable = false
        )

        column.addChild(button)
        column.onGeometryReady {
            column.pack()
            this.generateBoundingBox()
            alignColumn(column)
        }
        return button
    }

    /** Creates a [Row] from the supplied pre-built [Gui3DElement]s and appends it to the column named [columnName].
     * This is the natural way to add a horizontal group of buttons that were constructed elsewhere.

     * Note: if the elements were already added to a column via [addButton] you will want to remove them first,
     * or simply build the buttons manually and pass them here directly.
     * @param columnName Target column.
     * @param elements   The [Gui3DElement]s that make up the row.
     * @param margin     Horizontal spacing between elements in the row.
     * @param middleAlign If true the row is horizontally centred around its origin.
     * @return The newly created [Row]. */
    fun addRow(
        columnName: String,
        vararg elements: Gui3DElement,
        margin: Float = 0.5f,
        middleAlign: Boolean = true
    ): Row {
        val column = requireColumn(columnName)

        val row = Row(*elements, margin = margin, middleAlign = middleAlign)
        column.addChild(row)
        row.onGeometryReady {
            row.pack()
            column.pack()
            this.generateBoundingBox()
            alignColumn(column)
        }
        return row
    }

    /** Appends an arbitrary [Gui3DElement] to the named column.
     * This is a general-purpose escape method when [addButton] / [addRow] don't work. */
    fun addElement(columnName: String, element: Gui3DElement) {
        val column = requireColumn(columnName)
        column.addChild(element)
        column.pack()
        alignColumn(column)
    }

    /** Positions a packed column relative to the parent. Top-anchored columns hang below the offset,
     *  bottom-anchored ones grow upward from it. */
    protected open fun alignColumn(column: Column) {
        column.ifSpatial {
            position.set(positionOffset)
            if (columnAnchor == Gui3DElement.Anchor.Top) {
                position.y -= column.height * columnScale
            }
            needsUpdate = true
        }
    }

    /** Positions and parents a [Column] node to [parentNode].
     * The z-offset is nudged by the column's height so that taller menus don't clip into the controller model. */
    private fun attachColumn(column: Column) {
        column.ifSpatial {
            scale.set(columnScale)
            position.set(positionOffset)
            rotation.set(columnRotation)
        }
        parentNode.addChild(column)
    }

    /** Looks up a column by name or throws an exception. */
    private fun requireColumn(name: String): Column =
        columns[name] ?: throw IllegalArgumentException(
            "Column \"$name\" does not exist. Available columns: ${columns.keys}"
        )

    /** The name of the column that is currently visible, or null if no columns exist. */
    fun currentColumnName(): String? = columns.keys.toList().getOrNull(currentIndex)

    /** Advances to the next column in insertion order, wrapping around.
     * Call this from a VR controller button behaviour. */
    fun cycleNext() {
        if (columns.isEmpty()) return
        val columnList = columns.values.toList()
        columnList[currentIndex].visible = false
        currentIndex = (currentIndex + 1) % columnList.size
        // Inherit global visibility
        columnList[currentIndex].visible = isMenuVisible
        this.boundingBox = columnList[currentIndex].getMaximumBoundingBox()
        logger.debug("Cycled to menu \"${columnList[currentIndex].name}\"")
    }

    /** Advances to the previous column in insertion order, wrapping around. */
    fun cyclePrevious () {
        if (columns.isEmpty()) return
        val columnList = columns.values.toList()
        columnList[currentIndex].visible = false
        currentIndex = (currentIndex - 1).mod(columnList.size)
        // Inherit global visibility
        columnList[currentIndex].visible = isMenuVisible
        this.boundingBox = columnList[currentIndex].getMaximumBoundingBox()
        logger.debug("Cycled to menu \"${columnList[currentIndex].name}\"")
    }

    /** Jumps directly to the column named [name]. Useful when an external event should surface a particular menu page. */
    fun jumpTo(name: String) {
        val targetIndex = columns.keys.indexOf(name)
        require(targetIndex >= 0) { "No column named \"$name\" exists." }
        val list = columns.values.toList()
        list[currentIndex].visible = false
        currentIndex = targetIndex
        list[currentIndex].visible = isMenuVisible
        logger.debug("Jumped to menu \"$name\"")
    }

    /** Iterates over every [Button] in every column, including buttons that are nested inside [Row]s (one level deep). */
    private inline fun forEachButton(action: (Button) -> Unit) {
        for (column in columns.values) {
            for (child in column.children) {
                when (child) {
                    is Button -> action(child)
                    is Row -> child.children.filterIsInstance<Button>().forEach(action)
                }
            }
        }
    }

    /** Convenience: hide the menu entirely (all columns). */
    fun hideAll() {
        columns.values.forEach { it.visible = false }
        isMenuVisible = false
    }

    /** Shows or hides the entire menu (only the currently-selected column is affected). */
    fun toggleVisibility(wantVisible: Boolean? = null) {
        isMenuVisible = wantVisible ?: !isMenuVisible
    }

    /**
     * Overwrites [defaultColor] and re-applies it to every [Button] that is currently using the *old*
     * default resting color (i.e. buttons whose color was never individually overridden).
     * Buttons with a custom color are left untouched.
     * If you want to update *all* buttons unconditionally, use [setAllButtonColors].
     */
    fun setDefaultColor(color: Vector3f) {
        val old = defaultColor
        defaultColor = color
        forEachButton { if (it.defaultColor == old) it.box.material().diffuse = color }
    }

    /** Same logic as [setDefaultColor], but for [defaultPressedColor]. */
    fun setDefaultPressedColor(color: Vector3f) {
        defaultPressedColor = color
    }

    /** Same logic as [setDefaultColor], but for [defaultTouchingColor]. */
    fun setDefaultTouchingColor(color: Vector3f) {
        defaultTouchingColor = color
    }

    /** Unconditionally sets the resting, pressed, and touching colors on every
     * [Button] in every column. Handy for a global theme change. */
    fun setAllButtonColors(
        color: Vector3f = defaultColor,
        pressedColor: Vector3f = defaultPressedColor,
        touchingColor: Vector3f = defaultTouchingColor
    ) {
        forEachButton { button ->
            button.box.material().diffuse = color
             button.pressedColor  = pressedColor
             button.touchingColor = touchingColor
        }
    }

    override fun generateBoundingBox(includeChildren: Boolean): OrientedBoundingBox {
        val bb = getColumn(currentIndex).getMaximumBoundingBox()
        boundingBox = bb
        return bb
    }
}
