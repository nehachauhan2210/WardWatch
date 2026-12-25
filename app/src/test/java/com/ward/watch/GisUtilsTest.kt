package com.ward.watch

import com.ward.watch.data.local.SeedData
import com.ward.watch.utils.GisUtils
import com.ward.watch.utils.GisUtils.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GisUtilsTest {

    private val maninagar = SeedData.boundaries.getValue("ward_1")

    // About 100 m x 100 m near Indiranagar.
    private val square = listOf(
        LatLng(12.9700, 77.6400), LatLng(12.9709, 77.6400),
        LatLng(12.9709, 77.6409), LatLng(12.9700, 77.6409)
    )

    @Test
    fun `area and perimeter of a small square`() {
        // 0.0009 deg = 100.08 m north-south and 97.52 m east-west at this latitude.
        assertEquals(9_760.0, GisUtils.calculatePolygonAreaMeters2(square), 10.0)
        assertEquals(395.2, GisUtils.calculatePerimeterMeters(square), 0.5)
    }

    @Test
    fun `area and perimeter of the seeded Maninagar ward`() {
        // Expected values were worked out separately on the WGS84 ellipsoid.
        assertEquals(EXPECTED_WARD_AREA, GisUtils.calculatePolygonAreaMeters2(maninagar), EXPECTED_WARD_AREA * 0.01)
        assertEquals(EXPECTED_WARD_PERIMETER, GisUtils.calculatePerimeterMeters(maninagar), EXPECTED_WARD_PERIMETER * 0.01)
    }

    @Test
    fun `area does not depend on drawing direction`() {
        assertEquals(
            GisUtils.calculatePolygonAreaMeters2(square),
            GisUtils.calculatePolygonAreaMeters2(square.reversed()),
            0.001
        )
    }

    @Test
    fun `point in polygon uses the closing edge`() {
        assertTrue(GisUtils.isPointInPolygon(LatLng(12.97045, 77.64045), square))
        // West of the square: counted as inside if the last-to-first edge is skipped.
        val openedOnWest = listOf(square[1], square[2], square[3], square[0])
        assertFalse(GisUtils.isPointInPolygon(LatLng(12.97045, 77.6300), openedOnWest))
        assertFalse(GisUtils.isPointInPolygon(LatLng(12.97045, 77.6500), openedOnWest))
    }

    @Test
    fun `every seeded point is inside its own ward and no other`() {
        SeedData.localPoints.forEach { point ->
            val location = LatLng(point.latitude, point.longitude)
            val containing = SeedData.boundaries.filterValues { GisUtils.isPointInPolygon(location, it) }.keys
            assertEquals(point.name, setOf(point.wardId), containing)
        }
        assertTrue(SeedData.wards.size >= 5)
        assertTrue(SeedData.localPoints.size >= 25)
    }

    @Test
    fun `distance and all eight compass directions`() {
        val from = LatLng(12.9700, 77.6400)
        assertEquals(111.2, GisUtils.calculateDistanceMeters(from, LatLng(12.9710, 77.6400)), 0.1)

        val d = 0.001
        val expected = mapOf(
            "north" to LatLng(12.97 + d, 77.64), "north-east" to LatLng(12.97 + d, 77.64 + d),
            "east" to LatLng(12.97, 77.64 + d), "south-east" to LatLng(12.97 - d, 77.64 + d),
            "south" to LatLng(12.97 - d, 77.64), "south-west" to LatLng(12.97 - d, 77.64 - d),
            "west" to LatLng(12.97, 77.64 - d), "north-west" to LatLng(12.97 + d, 77.64 - d)
        )
        expected.forEach { (direction, to) ->
            assertEquals(direction, GisUtils.calculateCompassDirection(from, to))
        }
    }

    @Test
    fun `self intersection`() {
        assertFalse(GisUtils.isPolygonSelfIntersecting(square))
        val bowTie = listOf(square[0], square[2], square[1], square[3])
        assertTrue(GisUtils.isPolygonSelfIntersecting(bowTie))
    }

    @Test
    fun `centre is not pulled towards extra corners on one side`() {
        val extraCornersOnSouth = listOf(
            square[0], square[1], square[2], square[3],
            LatLng(12.9700, 77.6406), LatLng(12.9700, 77.6403)
        )
        val centre = GisUtils.calculatePolygonCentroid(extraCornersOnSouth)
        assertEquals(12.97045, centre.latitude, 1e-7)
        assertEquals(77.64045, centre.longitude, 1e-7)
    }

    private companion object {
        const val EXPECTED_WARD_AREA = 8855738.0
        const val EXPECTED_WARD_PERIMETER = 11910.0
    }
}
