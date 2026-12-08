package com.example

import com.example.domain.GpxAndFeedParsers
import com.example.domain.GpxMathAndRouting
import com.example.model.ExportMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxRoutingEngineTest {

    @Test
    fun cooldownCurveAndInverseMatchExpectedThresholds() {
        assertEquals(0.0, GpxMathAndRouting.estimateCooldownExact(0.15), 0.001)
        assertEquals(1.0, GpxMathAndRouting.estimateCooldownExact(2.0), 0.01)
        assertEquals(2.0, GpxMathAndRouting.estimateCooldownExact(5.0), 0.01)
        assertEquals(2.0, GpxMathAndRouting.cooldownToMaxKm(1.0), 0.01)
        assertEquals(5.0, GpxMathAndRouting.cooldownToMaxKm(2.0), 0.01)
    }

    @Test
    fun sampleRouteParsesDeduplicatesAndOptimizes() {
        val parsed = GpxAndFeedParsers.parseInput(GpxAndFeedParsers.SAMPLE_ROUTE_TEXT)
        assertNotNull(parsed)
        val pts = parsed!!.points
        assertEquals(13, pts.size)

        val dedup = GpxMathAndRouting.deduplicate(pts, 15.0)
        assertEquals(12, dedup.size)

        val optimized = GpxMathAndRouting.buildOptimizedList(
            source = pts,
            maxWaitMin = 1.0,
            minStopsTarget = 0,
            pruneSpikes = true,
            startPin = null,
            dedupFirst = true
        )
        assertTrue(optimized.size in 9..12)

        val gpx = GpxMathAndRouting.buildGpxString(optimized, ExportMode.ROUTE_ONLY, renameStops = true)
        assertTrue(gpx.contains("<rtept"))
        assertTrue(gpx.contains("<name>WP0</name>"))

        val reparsed = GpxAndFeedParsers.parseInput(gpx)
        assertNotNull(reparsed)
        assertEquals(optimized.size, reparsed!!.points.size)
    }

    @Test
    fun mixedFeedAndLocationLinksParseCleanly() {
        val feedPts = GpxAndFeedParsers.parseFeedText(GpxAndFeedParsers.SAMPLE_FEED_TEXT)
        assertEquals(9, feedPts.size)

        val pogo = GpxAndFeedParsers.parseLocationQuery("https://www.pogomap.info/location/53.3498/-6.2603")
        assertNotNull(pogo)
        assertEquals(53.3498, pogo!!.lat, 0.0001)
        assertEquals(-6.2603, pogo.lon, 0.0001)
    }
}
