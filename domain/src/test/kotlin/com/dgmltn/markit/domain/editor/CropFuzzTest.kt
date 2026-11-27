package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.CropBox
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Seeded random drags of the crop frame over straight, turned, aspect-locked, mirrored and
 * minimum-size frames, often resting against an image edge. Every move must keep the frame inside
 * the picture, move no side of it against the finger, and move it no further than the finger went.
 * Every drag starts from a frame no smaller than the minimum side.
 */
internal class CropFuzzTest : EditorTestBase() {
    private val minSide = 44f * pxPerDp
    private val findings = Findings()

    private enum class Kind {
        Straight,
        Turned,
        Locked,
        Flipped,
        Minimum,
    }

    private class Findings {
        val small = mutableListOf<String>()
        val outside = mutableListOf<String>()
        val against = mutableListOf<String>()
        val jumps = mutableListOf<String>()
        var moves = 0

        val all: List<String>
            get() = small + outside + against + jumps
    }

    @Test
    fun randomDragsStayInsideAndNeverMoveAgainstOrPastTheFinger() {
        val random = Random(SEED)

        repeat(DRAGS) { n ->
            val kind = Kind.entries[n % Kind.entries.size]
            val start = startFor(kind, random)
            drag(start, random, "$kind #$n")
        }

        assertTrue(findings.moves > DRAGS * MOVES / 2, "only ${findings.moves} moves were checked")
        assertTrue(
            findings.all.isEmpty(),
            "small=${findings.small.size} outside=${findings.outside.size} against=${findings.against.size} " +
                "jumps=${findings.jumps.size}\n" +
                findings.all.take(REPORTED).joinToString("\n"),
        )
    }

    private fun startFor(kind: Kind, random: Random): EditorState {
        val rotation =
            when (kind) {
                Kind.Straight -> 0f
                else -> if (random.nextInt(4) == 0) random.nextFloat() * 4f - 2f else random.angle()
            }
        val flip = kind == Kind.Flipped
        val transform = randomInsideTransform(kind, rotation, flip, random)
        var state = initial(Tool.Crop, document(transform = transform))
        if (kind == Kind.Locked) {
            val aspect = LOCKED.random(random)
            state = state.apply(EditorIntent.CropSetAspect(aspect))
        }
        if (random.nextBoolean()) {
            val centre = checkNotNull(state.crop).transform.crop.center
            val away = random.angle().toDouble()
            val far = Point(cos(away).toFloat(), sin(away).toFloat()) * FAR
            state = state.drag(centre, centre + far)
        }
        return state
    }

    private fun randomInsideTransform(
        kind: Kind,
        rotation: Float,
        flip: Boolean,
        random: Random,
    ): ImageTransform {
        while (true) {
            val width = if (kind == Kind.Minimum) minSide else minSide + random.nextFloat() * 700f
            val height =
                if (kind == Kind.Minimum && random.nextBoolean()) minSide
                else minSide + random.nextFloat() * 500f
            val centre =
                Point(
                    random.nextFloat() * imageSize.width,
                    random.nextFloat() * imageSize.height,
                )
            val transform = ImageTransform(CropBox(centre, width, height), rotation, flip)
            if (transform.isInside(imageSize)) return transform
        }
    }

    private fun drag(start: EditorState, random: Random, name: String) {
        val transform = checkNotNull(start.crop).transform
        if (min(transform.crop.width, transform.crop.height) < minSide - EPSILON) {
            findings.small += "$name: starts at ${transform.crop}"
        }
        val grab = grabPoint(transform, random)
        var state = reduce(start, EditorIntent.DragStart(grab))
        val gesture = state.gesture as? CropGesture ?: return
        val drift = random.angle().toDouble()
        val drive = Point(cos(drift).toFloat(), sin(drift).toFloat())
        var finger = grab
        repeat(MOVES) { move ->
            val step =
                if (random.nextInt(3) == 0) {
                    drive * (random.nextFloat() * 30f) +
                        Point(random.nextFloat() * 6f - 3f, random.nextFloat() * 6f - 3f)
                } else {
                    Point(random.nextFloat() * 60f - 30f, random.nextFloat() * 60f - 30f)
                }
            val next = reduce(state, EditorIntent.DragMove(finger + step))
            check(next, state, step, gesture, "$name move $move ${gesture.handle}")
            findings.moves++
            finger += step
            state = next
        }
    }

    private fun grabPoint(transform: ImageTransform, random: Random): Point {
        val corners = transform.crop.corners(transform.rotationDegrees)
        val edges = corners.indices.map { (corners[it] + corners[(it + 1) % 4]) * 0.5f }
        return (corners + edges + transform.crop.center).random(random)
    }

    /** One move of a drag: the frame [was] and is [now] after the finger moved [step]. */
    private class Move(
        val was: ImageTransform,
        val now: ImageTransform,
        val step: Point,
        val ratio: Float?,
        val name: String,
    ) {
        val local = Affine.rotate(-now.rotationDegrees).map(step)
        val reach = hypot(local.x, local.y)
        val dw = now.crop.width - was.crop.width
        val dh = now.crop.height - was.crop.height
    }

    private fun check(
        after: EditorState,
        before: EditorState,
        step: Point,
        gesture: CropGesture,
        name: String,
    ) {
        val session = checkNotNull(after.crop)
        val move =
            Move(
                checkNotNull(before.crop).transform,
                session.transform,
                step,
                session.aspect.ratio,
                name,
            )
        if (!move.now.isInside(imageSize)) findings.outside += "$name: outside ${move.now.crop}"
        when {
            gesture.handle == CropHandle.Body -> checkBody(move)
            move.ratio == null -> checkFree(move, localSides(gesture.handle, move.now.flipH))
            else -> checkLocked(move, move.ratio)
        }
    }

    private fun checkBody(move: Move) {
        val dc = move.now.crop.center - move.was.crop.center
        val step = move.step
        if (dc.x * step.x < -EPSILON || dc.y * step.y < -EPSILON) {
            findings.against += "${move.name}: centre moved $dc for finger $step"
        }
        val past = abs(dc.x) > abs(step.x) + EPSILON || abs(dc.y) > abs(step.y) + EPSILON
        if (past || abs(move.dw) > EPSILON || abs(move.dh) > EPSILON) {
            findings.jumps += "${move.name}: centre moved $dc, size (${move.dw}, ${move.dh})"
        }
    }

    private fun checkFree(move: Move, sides: Pair<Int, Int>) {
        val (sx, sy) = sides
        val size = "size (${move.dw}, ${move.dh})"
        if (move.dw * sx * move.local.x < -EPSILON || move.dh * sy * move.local.y < -EPSILON) {
            findings.against += "${move.name}: $size for local finger ${move.local}"
        }
        val idle = (sx == 0 && abs(move.dw) > EPSILON) || (sy == 0 && abs(move.dh) > EPSILON)
        val bound = move.reach + EPSILON
        if (idle || abs(move.dw) > bound || abs(move.dh) > bound) {
            findings.jumps += "${move.name}: $size for a finger step of ${move.reach}"
        }
    }

    private fun checkLocked(move: Move, ratio: Float) {
        val bound = move.reach * max(ratio, 1f / ratio) + EPSILON
        if (abs(move.dw) > bound || abs(move.dh) > bound) {
            findings.jumps +=
                "${move.name}: size (${move.dw}, ${move.dh}) for a finger step of ${move.reach}"
        }
    }

    /** Which sides of the box, along its own axes, [handle] drags, with a mirror undone. */
    private fun localSides(handle: CropHandle, flipH: Boolean): Pair<Int, Int> {
        val (x, y) =
            when (handle) {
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
        return (if (flipH) -x else x) to y
    }

    private fun Random.angle(): Float = nextFloat() * 80f - 40f

    private companion object {
        const val SEED = 20261127
        const val DRAGS = 3000
        const val MOVES = 25
        const val REPORTED = 12
        const val FAR = 3000f

        /** In image px: float noise allowed in a comparison. */
        const val EPSILON = 0.05f

        val LOCKED =
            listOf(
                CropAspect.Square,
                CropAspect.FourThree,
                CropAspect.ThreeFour,
                CropAspect.SixteenNine,
            )
    }
}
