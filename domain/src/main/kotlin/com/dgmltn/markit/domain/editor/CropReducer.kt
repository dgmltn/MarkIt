@file:Suppress("TooManyFunctions")

package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.CropBox
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.EditorDocument
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val CROP_HANDLE_RADIUS_DP = 22f
private const val MIN_CROP_SIDE_DP = 44f
private const val QUARTER_TURN = 90f
private const val FULL_TURN = 360f
private const val SEARCH_STEPS = 20

/**
 * In image px: how far a searched frame stops short of where it would touch the image edge, so it
 * never rests on the edge of the half-pixel tolerance, where float noise decides whether it fits.
 */
private const val EDGE_MARGIN = 0.05f

/** In image px and degrees: a frame within this of the document's is no change. */
private const val SAME_FRAME_TOLERANCE = 0.01f

/** A restored box whose ratio is within this fraction of the chosen aspect keeps that aspect. */
private const val ASPECT_TOLERANCE = 0.01f

/**
 * Drags [handle] of the [original] frame by the distance dragged from [grab]. Along the frame's own
 * axes, [applied] is the part of the drag the frame shows and [reached] is the whole drag at the
 * last move.
 */
data class CropGesture(
    val handle: CropHandle,
    val original: CropBox,
    val grab: Point,
    override val live: EditorDocument,
    val applied: Point = Point(0f, 0f),
    val reached: Point = Point(0f, 0f),
) : Gesture

/**
 * Applies a drag or pinch to the open crop session, committing the frame when it ends. Returns null
 * when no session is open or [intent] is none of these.
 */
internal fun EditorState.whileCropping(intent: EditorIntent): EditorState? {
    val session = crop ?: return null
    return when (intent) {
        is EditorIntent.DragStart -> startCropDrag(session, intent.point)
        is EditorIntent.DragMove -> continueCropDrag(session, intent.point)
        EditorIntent.DragEnd,
        EditorIntent.PinchEnd -> commitCrop()
        EditorIntent.DragCancel -> cancelCropDrag(session)
        is EditorIntent.Pinch -> cancelCropDrag(session).pinchCrop(intent)
        else -> null
    }
}

/**
 * Zooms, twists and pans the picture under the frame, which a second finger does in place of any
 * drag. A twist that would shrink the frame below the minimum side is left out of the step.
 */
private fun EditorState.pinchCrop(intent: EditorIntent.Pinch): EditorState {
    val session = crop ?: return this
    val minSide = MIN_CROP_SIDE_DP * imagePxPerDp
    fun pinchedBy(twist: Float) =
        session.pinched(intent.zoom, twist, intent.pan, minSide).fittedInside(imageSize)
    val twisted = pinchedBy(intent.rotationDegrees)
    val floor = min(minSide, session.transform.crop.shorterSide) - SAME_FRAME_TOLERANCE
    return withCrop(if (twisted.transform.crop.shorterSide < floor) pinchedBy(0f) else twisted)
}

private val CropBox.shorterSide: Float
    get() = min(width, height)

/** Each of these is one undo step, or none when it leaves the frame as it was. */
internal fun EditorState.cropIntent(intent: EditorIntent.CropIntent): EditorState {
    val session = crop ?: return this
    val edited =
        when (intent) {
            is EditorIntent.CropSetAspect ->
                session.withAspect(intent.aspect, MIN_CROP_SIDE_DP * imagePxPerDp, imageSize)
            EditorIntent.CropRotate -> session.rotated()
            EditorIntent.CropFlip -> session.flipped()
            EditorIntent.CropReset -> CropSession(ImageTransform.full(imageSize))
            EditorIntent.SettleCrop -> session
        }
    return withCrop(edited).commitCrop()
}

/**
 * Ends any drag of the frame and records the session's frame as one undo step. A frame that differs
 * from the document's by no more than float noise adds no step and snaps back to the document's.
 */
internal fun EditorState.commitCrop(): EditorState {
    val session = crop ?: return this
    val committed = history.present.transform
    return if (session.transform.isCloseTo(committed)) {
        copy(crop = session.copy(transform = committed), gesture = null)
    } else {
        copy(
            history = history.commit(history.present.copy(transform = session.transform)),
            gesture = null,
        )
    }
}

/**
 * Moves the open session's frame to the document's after an undo or redo. The aspect stays while
 * the restored box still has its ratio, switches to its turned twin when the box has that ratio
 * instead, and is otherwise Free.
 */
internal fun EditorState.cropFollowingHistory(): EditorState {
    val session = crop ?: return this
    val transform = history.present.transform
    val twin = session.aspect.turned
    val aspect =
        when {
            session.aspect.isRatioOf(transform.crop) -> session.aspect
            twin.ratio != null && twin.isRatioOf(transform.crop) -> twin
            else -> CropAspect.Free
        }
    return copy(crop = CropSession(transform, aspect))
}

private fun CropAspect.isRatioOf(box: CropBox): Boolean =
    ratio == null || abs(box.width / box.height - ratio) <= ratio * ASPECT_TOLERANCE

private fun ImageTransform.isCloseTo(other: ImageTransform): Boolean =
    flipH == other.flipH &&
        (rotationDegrees - other.rotationDegrees).withinOneTurn().let {
            min(it, FULL_TURN - it) <= SAME_FRAME_TOLERANCE
        } &&
        crop.center.x.isCloseTo(other.crop.center.x) &&
        crop.center.y.isCloseTo(other.crop.center.y) &&
        crop.width.isCloseTo(other.crop.width) &&
        crop.height.isCloseTo(other.crop.height)

private fun Float.isCloseTo(other: Float): Boolean = abs(this - other) <= SAME_FRAME_TOLERANCE

/** The same angle in `[0, 360)` degrees. */
private fun Float.withinOneTurn(): Float {
    val turned = this % FULL_TURN
    val positive = if (turned < 0f) turned + FULL_TURN else turned
    return if (positive >= FULL_TURN) 0f else positive
}

private fun EditorState.withCrop(session: CropSession): EditorState = copy(crop = session)

private fun EditorState.startCropDrag(session: CropSession, point: Point): EditorState {
    val box = session.transform.crop
    val handle = session.transform.handleAt(point, CROP_HANDLE_RADIUS_DP * imagePxPerDp)
    return copy(
        hint = null,
        gesture = handle?.let { CropGesture(it, box, point, history.present) },
    )
}

private fun EditorState.continueCropDrag(session: CropSession, point: Point): EditorState {
    val gesture = gesture as? CropGesture ?: return this
    val transform = session.transform
    val delta = point - gesture.grab
    return if (gesture.handle == CropHandle.Body) {
        val box = gesture.original.slidInside(delta, transform.rotationDegrees, imageSize)
        withCrop(session.copy(transform = transform.copy(crop = box)))
    } else {
        resizeCropDrag(session, gesture, Affine.rotate(-transform.rotationDegrees).map(delta))
    }
}

/** Resizes the frame for a drag that has reached [reached] along the frame's own axes. */
private fun EditorState.resizeCropDrag(
    session: CropSession,
    gesture: CropGesture,
    reached: Point,
): EditorState {
    val transform = session.transform
    val ratio = session.aspect.ratio
    val resize = { local: Point ->
        gesture.original.resized(
            handle = gesture.handle,
            localDelta = local,
            transform = transform,
            ratio = ratio,
            minSide = MIN_CROP_SIDE_DP * imagePxPerDp,
        )
    }
    val fits = { local: Point -> transform.copy(crop = resize(local)).isInside(imageSize) }
    val applied =
        if (ratio == null) {
            freeDrag(gesture.applied, gesture.reached, reached, fits)
        } else {
            reached * (furthestFitting(reached.length) { fits(reached * it) } ?: 0f)
        }
    val box = if (fits(applied)) resize(applied) else gesture.original
    return copy(
        crop = session.copy(transform = transform.copy(crop = box)),
        gesture = gesture.copy(applied = applied, reached = reached),
    )
}

/**
 * The drag, along the frame's own axes, that a free frame shows once the finger has dragged
 * [reached], given that it showed [applied] when the finger had dragged [before]. Each side moves
 * only towards the finger, never while the finger moves away on that axis, and by no more than the
 * finger moved. Where all of that would leave the picture, both sides take one common share of
 * their move and then each takes, on its own, the room that is left.
 */
private fun freeDrag(
    applied: Point,
    before: Point,
    reached: Point,
    fits: (Point) -> Boolean,
): Point {
    val step = (reached - before).length
    fun axis(from: Float, was: Float, to: Float): Float {
        val towards = to - from
        return if (towards * (to - was) < 0f) from else from + towards.coerceIn(-step, step)
    }
    val goal = Point(axis(applied.x, before.x, reached.x), axis(applied.y, before.y, reached.y))
    return if (fits(goal)) goal else slidTowards(applied, goal, fits)
}

private fun slidTowards(from: Point, goal: Point, fits: (Point) -> Boolean): Point {
    val move = goal - from
    val shared =
        from + move * (furthestFitting(move.length) { fits(from + move * it) } ?: return from)
    val wider =
        Point(goal.x - shared.x, 0f).let { rest ->
            shared + rest * (furthestFitting(rest.length) { fits(shared + rest * it) } ?: 0f)
        }
    val rest = Point(0f, goal.y - wider.y)
    return wider + rest * (furthestFitting(rest.length) { fits(wider + rest * it) } ?: 0f)
}

private val Point.length: Float
    get() = distanceTo(Point(0f, 0f))

/**
 * Moves the box by [delta], each image axis stopping where the box meets that edge of the image. An
 * axis on which the box already reaches past the image does not move further out.
 */
private fun CropBox.slidInside(delta: Point, rotationDegrees: Float, imageSize: Size): CropBox {
    val extents = extents(rotationDegrees)
    fun axis(from: Float, by: Float, extent: Float, length: Float): Float =
        (from + by).coerceIn(min(extent, from), max(length - extent, from))
    return copy(
        center =
            Point(
                axis(center.x, delta.x, extents.x, imageSize.width),
                axis(center.y, delta.y, extents.y, imageSize.height),
            ),
    )
}

private fun EditorState.cancelCropDrag(session: CropSession): EditorState {
    val gesture = gesture as? CropGesture ?: return this
    val restored = session.transform.copy(crop = gesture.original)
    return copy(crop = session.copy(transform = restored), gesture = null)
}

/**
 * The largest fraction of a move [reach] image px long, found by bisection, at which [fits] holds,
 * less [EDGE_MARGIN]; null when not even the start fits.
 */
private fun furthestFitting(reach: Float, fits: (Float) -> Boolean): Float? =
    when {
        fits(1f) -> 1f
        !fits(0f) -> null
        else -> {
            var low = 0f
            var high = 1f
            repeat(SEARCH_STEPS) {
                val mid = (low + high) / 2f
                if (fits(mid)) low = mid else high = mid
            }
            if (reach > 0f) max(0f, low - EDGE_MARGIN / reach) else low
        }
    }

/** The frame part under [point], preferring corners, then edges, then the inside. */
private fun ImageTransform.handleAt(point: Point, radius: Float): CropHandle? {
    val local = Affine.rotate(-rotationDegrees).map(point - crop.center)
    val sx = side(local.x, crop.width / 2f, radius)
    val sy = side(local.y, crop.height / 2f, radius)
    return if (sx == null || sy == null) null else cropHandle(if (flipH) -sx else sx, sy)
}

/**
 * Which side of a span of half-length [half] about 0 that [offset] is within [radius] of: -1 or 1,
 * 0 for well inside, or null for outside. The middle half always counts as inside, so a frame too
 * small for its handles to leave room can still be moved.
 */
private fun side(offset: Float, half: Float, radius: Float): Int? =
    when {
        abs(offset) > half + radius -> null
        abs(offset) < max(half - radius, half / 2f) -> 0
        offset < 0f -> -1
        else -> 1
    }

private fun cropHandle(screenX: Int, screenY: Int): CropHandle =
    when (screenY) {
        -1 ->
            when (screenX) {
                -1 -> CropHandle.TopLeft
                1 -> CropHandle.TopRight
                else -> CropHandle.Top
            }
        1 ->
            when (screenX) {
                -1 -> CropHandle.BottomLeft
                1 -> CropHandle.BottomRight
                else -> CropHandle.Bottom
            }
        else ->
            when (screenX) {
                -1 -> CropHandle.Left
                1 -> CropHandle.Right
                else -> CropHandle.Body
            }
    }

/** Which side of the box, along its own axes, [this] handle drags, with the flip undone. */
private fun CropHandle.localSides(flipH: Boolean): Pair<Int, Int> {
    val (screenX, y) =
        when (this) {
            CropHandle.TopLeft -> -1 to -1
            CropHandle.Top -> 0 to -1
            CropHandle.TopRight -> 1 to -1
            CropHandle.Right -> 1 to 0
            CropHandle.BottomRight -> 1 to 1
            CropHandle.Bottom -> 0 to 1
            CropHandle.BottomLeft -> -1 to 1
            CropHandle.Left -> -1 to 0
            CropHandle.Body -> 0 to 0
        }
    return (if (flipH) -screenX else screenX) to y
}

/**
 * Moves the sides [handle] drags by [localDelta] (along the box's own axes) while the opposite
 * sides stay put. A locked [ratio] lets the larger of the two dragged sizes win; an edge handle
 * then grows the other axis evenly about the centre.
 */
@Suppress("LongParameterList")
private fun CropBox.resized(
    handle: CropHandle,
    localDelta: Point,
    transform: ImageTransform,
    ratio: Float?,
    minSide: Float,
): CropBox {
    val (sx, sy) = handle.localSides(transform.flipH)
    var newWidth = width + sx * localDelta.x
    var newHeight = height + sy * localDelta.y
    if (ratio != null) {
        when {
            sy == 0 -> newHeight = newWidth / ratio
            sx == 0 -> newWidth = newHeight * ratio
            newWidth / ratio >= newHeight -> newHeight = newWidth / ratio
            else -> newWidth = newHeight * ratio
        }
    }
    if (min(newWidth, newHeight) < minSide) {
        if (ratio == null) {
            newWidth = max(newWidth, minSide)
            newHeight = max(newHeight, minSide)
        } else {
            newWidth = minSide * max(1f, ratio)
            newHeight = newWidth / ratio
        }
    }
    val localShift = Point(sx * (newWidth - width) / 2f, sy * (newHeight - height) / 2f)
    return CropBox(
        center = center + Affine.rotate(transform.rotationDegrees).map(localShift),
        width = newWidth,
        height = newHeight,
    )
}

/**
 * Zooms, twists and pans the picture under the fixed frame. On screen the picture turns by
 * `-rotationDegrees`, or by `+rotationDegrees` once mirrored, so a clockwise twist subtracts unless
 * flipped. Zooming in stops once the shorter side reaches [minSide], and never grows a box that is
 * already smaller.
 */
private fun CropSession.pinched(
    zoom: Float,
    twistDegrees: Float,
    pan: Point,
    minSide: Float,
): CropSession {
    val box = transform.crop
    val twist = if (transform.flipH) twistDegrees else -twistDegrees
    val rotation = (transform.rotationDegrees + twist).withinOneTurn()
    val maxZoom = max(1f, min(box.width, box.height) / minSide)
    val scale = if (zoom > 0f) min(zoom, maxZoom) else 1f
    val moved =
        CropBox(center = box.center - pan, width = box.width / scale, height = box.height / scale)
    return copy(transform = transform.copy(crop = moved, rotationDegrees = rotation))
}

private fun CropSession.fittedInside(imageSize: Size): CropSession =
    copy(
        transform =
            transform.copy(crop = transform.crop.fitted(transform.rotationDegrees, imageSize)),
    )

/**
 * Clamps the centre to where a box this size fits, or to the middle of an axis it overflows, then
 * shrinks the box about that centre until it fits.
 */
private fun CropBox.fitted(rotationDegrees: Float, imageSize: Size): CropBox {
    val (extentX, extentY) = extents(rotationDegrees)
    val centre =
        Point(
            center.x.clampedFor(extentX, imageSize.width),
            center.y.clampedFor(extentY, imageSize.height),
        )
    val room =
        min(
            min(centre.x, imageSize.width - centre.x) / extentX,
            min(centre.y, imageSize.height - centre.y) / extentY,
        )
    val scale = min(1f, room)
    return CropBox(centre, width * scale, height * scale)
}

/**
 * Half the width and half the height of the image-axis bounds of the box turned by
 * [rotationDegrees].
 */
private fun CropBox.extents(rotationDegrees: Float): Point {
    val radians = Math.toRadians(rotationDegrees.toDouble())
    val cos = abs(cos(radians)).toFloat()
    val sin = abs(sin(radians)).toFloat()
    return Point((width * cos + height * sin) / 2f, (width * sin + height * cos) / 2f)
}

private fun Float.clampedFor(extent: Float, length: Float): Float =
    if (extent * 2f >= length) length / 2f else coerceIn(extent, length - extent)

/**
 * The largest box of [aspect] inside the current one, about the same centre. A box that would be
 * shorter than [minSide] keeps its shorter side at [minSide] and grows the other, moving only as
 * far as it must to stay inside the picture; when that cannot fit, the frame stays as it is.
 */
private fun CropSession.withAspect(
    aspect: CropAspect,
    minSide: Float,
    imageSize: Size,
): CropSession {
    val box = transform.crop
    val ratio = aspect.ratio ?: return copy(aspect = aspect)
    val snapped =
        if (box.width / box.height > ratio) {
            box.copy(width = box.height * ratio)
        } else {
            box.copy(height = box.width / ratio)
        }
    val sized =
        if (snapped.shorterSide >= minSide - SAME_FRAME_TOLERANCE) snapped
        else box.grownToMinimum(ratio, minSide, transform.rotationDegrees, imageSize)
    return CropSession(transform.copy(crop = sized ?: box), aspect)
}

/** A box of [ratio] whose shorter side is [minSide], moved inside the image; null if none fits. */
private fun CropBox.grownToMinimum(
    ratio: Float,
    minSide: Float,
    rotationDegrees: Float,
    imageSize: Size,
): CropBox? {
    val grown =
        if (ratio >= 1f) copy(width = minSide * ratio, height = minSide)
        else copy(width = minSide, height = minSide / ratio)
    val (extentX, extentY) = grown.extents(rotationDegrees)
    if (extentX * 2f > imageSize.width || extentY * 2f > imageSize.height) return null
    return grown.copy(
        center =
            Point(
                center.x.clampedFor(extentX, imageSize.width),
                center.y.clampedFor(extentY, imageSize.height),
            ),
    )
}

/** Turns frame and picture together, so a ratio that has a turned twin switches to it. */
private fun CropSession.rotated(): CropSession {
    val box = transform.crop
    val turned =
        transform.copy(
            crop = box.copy(width = box.height, height = box.width),
            rotationDegrees = (transform.rotationDegrees + QUARTER_TURN).withinOneTurn(),
        )
    return CropSession(turned, aspect.turned)
}

private val CropAspect.turned: CropAspect
    get() =
        when (this) {
            CropAspect.Free,
            CropAspect.Square -> this
            CropAspect.FourThree -> CropAspect.ThreeFour
            CropAspect.ThreeFour -> CropAspect.FourThree
            CropAspect.SixteenNine -> CropAspect.Free
        }

private fun CropSession.flipped(): CropSession =
    copy(transform = transform.copy(flipH = !transform.flipH))
