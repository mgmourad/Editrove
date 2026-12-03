// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.domain.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitLayoutTest {

    private fun snap(p: Float, hinge: Float? = null) = (SplitLayout.release(p, hinge) as SplitLayout.Release.Snap).position

    @Test fun `snaps to the nearest third or half`() {
        assertEquals(SplitLayout.THIRD, snap(0.30f), 1e-6f)
        assertEquals(SplitLayout.THIRD, snap(0.20f), 1e-6f)
        assertEquals(SplitLayout.HALF, snap(0.45f), 1e-6f)
        assertEquals(SplitLayout.HALF, snap(0.55f), 1e-6f)
        assertEquals(SplitLayout.TWO_THIRDS, snap(0.62f), 1e-6f)
        assertEquals(SplitLayout.TWO_THIRDS, snap(0.85f), 1e-6f)
    }

    @Test fun `an edge gives way to full view, either side`() {
        assertEquals(SplitLayout.Release.FullView, SplitLayout.release(0.05f))
        assertEquals(SplitLayout.Release.FullView, SplitLayout.release(SplitLayout.EDGE))
        assertEquals(SplitLayout.Release.FullView, SplitLayout.release(0.95f))
        assertTrue(SplitLayout.release(0.15f) is SplitLayout.Release.Snap)
    }

    @Test fun `a hinge near the middle replaces the half`() {
        assertEquals(listOf(SplitLayout.THIRD, 0.52f, SplitLayout.TWO_THIRDS), SplitLayout.snapPoints(0.52f))
        assertEquals(0.52f, snap(0.49f, 0.52f), 1e-6f)
    }

    @Test fun `a hinge away from the regular points is one more`() {
        assertEquals(4, SplitLayout.snapPoints(0.42f).size)
        assertEquals(0.42f, snap(0.41f, 0.42f), 1e-6f)
    }

    @Test fun `a hinge outside the range is ignored`() {
        assertEquals(3, SplitLayout.snapPoints(0.1f).size)
        assertEquals(3, SplitLayout.snapPoints(null).size)
    }

    @Test fun `hinge position in the split area`() {
        // 2256px wide, 64dp rail at 2.625 density = 168px; hinge at the screen's middle
        val p = SplitLayout.hingePosition(1128f, 168f, 2256f - 168f)!!
        assertEquals(0.4598f, p, 1e-3f)
        // so close to the middle that it takes the half's place
        assertEquals(listOf(SplitLayout.THIRD, p, SplitLayout.TWO_THIRDS), SplitLayout.snapPoints(p))
        assertNull(SplitLayout.hingePosition(100f, 168f, 2000f))
    }

    @Test fun `dragging is held short of the very edge`() {
        assertEquals(SplitLayout.DRAG_MIN, SplitLayout.clampDrag(-0.3f))
        assertEquals(SplitLayout.DRAG_MAX, SplitLayout.clampDrag(1.4f))
        assertEquals(0.4f, SplitLayout.clampDrag(0.4f))
    }

    @Test fun `stored positions are made safe`() {
        assertEquals(SplitLayout.HALF, SplitLayout.sanitize(null))
        assertEquals(SplitLayout.HALF, SplitLayout.sanitize(Float.NaN))
        assertEquals(SplitLayout.HALF, SplitLayout.sanitize(0.02f))
        assertEquals(0.4f, SplitLayout.sanitize(0.4f))
    }

    @Test fun `ticks once for each point passed`() {
        assertEquals(SplitLayout.HALF, SplitLayout.crossed(0.45f, 0.52f))
        assertEquals(SplitLayout.HALF, SplitLayout.crossed(0.52f, 0.45f))
        assertNull(SplitLayout.crossed(0.40f, 0.45f))
        assertEquals(SplitLayout.EDGE, SplitLayout.crossed(0.13f, 0.10f))
    }

    @Test fun `automatic direction follows the screen's shape`() {
        assertEquals(SplitDirection.SIDE_BY_SIDE, SplitLayout.direction(860f, 760f, SplitDirection.AUTO))
        // Galaxy Z Fold 7 inner screen (2256 x 2504 px): near square, stays side by side
        assertEquals(SplitDirection.SIDE_BY_SIDE, SplitLayout.direction(859f, 954f, SplitDirection.AUTO))
        assertEquals(SplitDirection.STACKED, SplitLayout.direction(600f, 960f, SplitDirection.AUTO))
        assertEquals(SplitDirection.SIDE_BY_SIDE, SplitLayout.direction(760f, 860f, SplitDirection.SIDE_BY_SIDE))
        assertEquals(SplitDirection.STACKED, SplitLayout.direction(860f, 760f, SplitDirection.STACKED))
    }

    @Test fun `feed density by width`() {
        assertEquals(FeedDensity.COMPACT, SplitLayout.density(280f))
        // the hinge on a Galaxy Z Fold 7 leaves the news about 316dp: still two columns
        assertEquals(FeedDensity.STANDARD, SplitLayout.density(316f))
        assertEquals(FeedDensity.COMPACT, SplitLayout.density(229f))
        assertEquals(FeedDensity.STANDARD, SplitLayout.density(420f))
        assertEquals(FeedDensity.WIDE, SplitLayout.density(600f))
        assertEquals(FeedDensity.WIDEST, SplitLayout.density(950f))
    }

    @Test fun `positions are kept per direction`() {
        val p = SplitPrefs().with(SplitDirection.SIDE_BY_SIDE, 0.33f).with(SplitDirection.STACKED, 0.66f)
        assertEquals(0.33f, p.position(SplitDirection.SIDE_BY_SIDE))
        assertEquals(0.66f, p.position(SplitDirection.STACKED))
    }

    @Test fun `each point has its own feel`() {
        assertEquals(SplitLayout.Mark.THIRD, SplitLayout.markOf(SplitLayout.THIRD))
        assertEquals(SplitLayout.Mark.HALF, SplitLayout.markOf(SplitLayout.HALF))
        assertEquals(SplitLayout.Mark.HINGE, SplitLayout.markOf(0.46f, 0.46f))
        assertEquals(SplitLayout.Mark.EDGE, SplitLayout.markOf(SplitLayout.EDGE))
    }

    @Test fun `the guide lights near a snap point only`() {
        assertEquals(SplitLayout.HALF, SplitLayout.magnet(0.53f))
        assertNull(SplitLayout.magnet(0.42f))
        assertNull(SplitLayout.magnet(0.08f))
        assertTrue(SplitLayout.inEdge(0.9f))
    }

    @Test fun `past an edge mark the divider resists`() {
        assertEquals(0.5f, SplitLayout.rubber(0.5f))
        assertEquals(SplitLayout.EDGE - 0.1f * SplitLayout.RUBBER, SplitLayout.rubber(SplitLayout.EDGE - 0.1f), 1e-6f)
        assertEquals(SplitLayout.DRAG_MAX, SplitLayout.rubber(2f))
        assertTrue(SplitLayout.inEdge(SplitLayout.rubber(0.05f)))
        assertEquals(0f, SplitLayout.edgePull(0.5f))
        assertEquals(1f, SplitLayout.edgePull(SplitLayout.DRAG_MIN), 1e-6f)
    }
}
