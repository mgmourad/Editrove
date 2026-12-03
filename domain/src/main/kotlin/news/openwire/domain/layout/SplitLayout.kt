// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.layout

import kotlin.math.abs

/** Which way the unfolded split runs. */
enum class SplitDirection { AUTO, SIDE_BY_SIDE, STACKED }

/** How the feed lays itself out for the room it has. */
enum class FeedDensity(val columns: Int) { COMPACT(1), STANDARD(2), WIDE(3), WIDEST(4) }

/**
 * The movable split between the feed and the reader (plans/0.9.9-split-divider.md).
 * A position is the feed's share of the split area, 0..1 (the rail is not part of it).
 */
object SplitLayout {

    const val THIRD = 1f / 3f
    const val HALF = 0.5f
    const val TWO_THIRDS = 2f / 3f

    /** Released this close to an edge, the split gives way to Full view. */
    const val EDGE = 0.12f

    /** How far the divider can be dragged (a little past [EDGE], so the collapse is felt). */
    const val DRAG_MIN = 0.06f
    const val DRAG_MAX = 0.94f

    /** A hinge this close to a regular snap point replaces it rather than sitting beside it. */
    private const val MERGE = 0.06f

    /** Where the divider settles: ⅓, ½, ⅔, and the hinge (when the phone reports one inside the range). */
    fun snapPoints(hinge: Float? = null): List<Float> {
        val base = listOf(THIRD, HALF, TWO_THIRDS)
        val h = hinge?.takeIf { it in THIRD - MERGE..TWO_THIRDS + MERGE } ?: return base
        return (base.filter { abs(it - h) > MERGE } + h).sorted()
    }

    /** What letting go of the divider at [position] does. */
    sealed interface Release {
        data class Snap(val position: Float) : Release
        /** Dragged to an edge: switch to Full view (the saved position stays as it was). */
        data object FullView : Release
    }

    fun release(position: Float, hinge: Float? = null): Release =
        if (position <= EDGE || position >= 1f - EDGE) Release.FullView
        else Release.Snap(nearest(position, hinge))

    fun nearest(position: Float, hinge: Float? = null): Float = snapPoints(hinge).minBy { abs(it - position) }

    fun clampDrag(position: Float): Float = position.coerceIn(DRAG_MIN, DRAG_MAX)

    /** Past the edge marks the divider gives only part of the finger's travel (a rubber band). */
    const val RUBBER = 0.45f

    /** Where the divider shows for the finger's [raw] position: free between the edge marks, resisting past them. */
    fun rubber(raw: Float): Float = clampDrag(
        when {
            raw < EDGE -> EDGE - (EDGE - raw) * RUBBER
            raw > 1f - EDGE -> 1f - EDGE + (raw - (1f - EDGE)) * RUBBER
            else -> raw
        },
    )

    /** How far into an edge's band the divider is pulled, 0 (not at all) to 1 (as far as it goes). */
    fun edgePull(position: Float): Float = when {
        position < EDGE -> (EDGE - position) / (EDGE - DRAG_MIN)
        position > 1f - EDGE -> (position - (1f - EDGE)) / (DRAG_MAX - (1f - EDGE))
        else -> 0f
    }.coerceIn(0f, 1f)

    /** A stored position made safe (old or hand-edited values land on the nearest snap point). */
    fun sanitize(position: Float?): Float =
        if (position == null || position.isNaN() || position <= EDGE || position >= 1f - EDGE) HALF else position

    /** The snap point passed while dragging from [from] to [to], if any (for a light tick). */
    fun crossed(from: Float, to: Float, hinge: Float? = null): Float? {
        if (from == to) return null
        val lo = minOf(from, to); val hi = maxOf(from, to)
        return (snapPoints(hinge) + listOf(EDGE, 1f - EDGE)).firstOrNull { it > lo && it <= hi }
    }

    /** Automatic stacks only on a clearly tall screen (a near-square inner screen, like the Fold's, stays side by side). */
    const val TALL = 1.2f

    /** Side by side unless the screen is clearly taller than wide (Automatic); a chosen direction is kept. */
    fun direction(widthDp: Float, heightDp: Float, choice: SplitDirection): SplitDirection = when (choice) {
        SplitDirection.AUTO -> if (heightDp > widthDp * TALL) SplitDirection.STACKED else SplitDirection.SIDE_BY_SIDE
        else -> choice
    }

    /** What kind of point the divider is passing (each has its own feel). */
    enum class Mark { THIRD, HALF, HINGE, EDGE }

    fun markOf(point: Float, hinge: Float? = null): Mark = when {
        point == EDGE || point == 1f - EDGE -> Mark.EDGE
        hinge != null && point == hinge -> Mark.HINGE
        abs(point - HALF) < 0.001f -> Mark.HALF
        else -> Mark.THIRD
    }

    /** The snap point the divider would settle on if let go now, when it is close enough to light its guide. */
    const val MAGNET = 0.05f

    fun magnet(position: Float, hinge: Float? = null): Float? =
        if (position <= EDGE || position >= 1f - EDGE) null
        else nearest(position, hinge).takeIf { abs(it - position) <= MAGNET }

    /** Past the edge: letting go now opens Full view. */
    fun inEdge(position: Float): Boolean = position <= EDGE || position >= 1f - EDGE

    /** The feed's layout for its width (decided at thresholds, so a drag doesn't change it every frame). */
    fun density(feedWidthDp: Float): FeedDensity = when {
        feedWidthDp < 300f -> FeedDensity.COMPACT
        feedWidthDp < 600f -> FeedDensity.STANDARD
        feedWidthDp < 900f -> FeedDensity.WIDE
        else -> FeedDensity.WIDEST
    }

    /** The hinge's place in the split area, from its centre and the area's start and size (any unit). */
    fun hingePosition(hingeCenter: Float, areaStart: Float, areaSize: Float): Float? =
        if (areaSize <= 0f) null else ((hingeCenter - areaStart) / areaSize).takeIf { it in 0f..1f }
}

/** The reader's split as they left it, per direction. */
data class SplitPrefs(
    val sideBySide: Float = SplitLayout.HALF,
    val stacked: Float = SplitLayout.HALF,
    /** Reader on the left (or on top when stacked) instead of the feed. */
    val swapped: Boolean = false,
    val direction: SplitDirection = SplitDirection.AUTO,
) {
    fun position(dir: SplitDirection): Float = if (dir == SplitDirection.STACKED) stacked else sideBySide
    fun with(dir: SplitDirection, position: Float): SplitPrefs =
        if (dir == SplitDirection.STACKED) copy(stacked = position) else copy(sideBySide = position)
}
