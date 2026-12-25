package com.ward.watch.utils

import kotlin.math.*

object GisUtils {

    data class LatLng(val latitude: Double, val longitude: Double)

    fun isPointInPolygon(point: LatLng, polygon: List<LatLng>): Boolean {
        if (polygon.size < 3) return false
        var intersectCount = 0
        val lat = point.latitude
        val lng = point.longitude

        // The last corner joins back to the first, so the closing edge is always tested too.
        for (i in polygon.indices) {
            val p1 = polygon[i]
            val p2 = polygon[(i + 1) % polygon.size]

            if (lat > min(p1.latitude, p2.latitude) && lat <= max(p1.latitude, p2.latitude) &&
                lng <= max(p1.longitude, p2.longitude) && p1.latitude != p2.latitude
            ) {
                val lngIntersection = (lat - p1.latitude) * (p2.longitude - p1.longitude) / (p2.latitude - p1.latitude) + p1.longitude
                if (p1.longitude == p2.longitude || lng <= lngIntersection) {
                    intersectCount++
                }
            }
        }
        return (intersectCount % 2 != 0)
    }

    fun calculateDistanceMeters(p1: LatLng, p2: LatLng): Double {
        val R = 6371000.0 // Earth radius in meters
        val dLat = Math.toRadians(p2.latitude - p1.latitude)
        val dLon = Math.toRadians(p2.longitude - p1.longitude)
        val lat1 = Math.toRadians(p1.latitude)
        val lat2 = Math.toRadians(p2.latitude)

        val a = sin(dLat / 2).pow(2) + sin(dLon / 2).pow(2) * cos(lat1) * cos(lat2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return R * c
    }

    fun calculateCompassDirection(p1: LatLng, p2: LatLng): String {
        val lat1 = Math.toRadians(p1.latitude)
        val lat2 = Math.toRadians(p2.latitude)
        val dLon = Math.toRadians(p2.longitude - p1.longitude)

        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        var bearing = Math.toDegrees(atan2(y, x))
        bearing = (bearing + 360) % 360

        val directions = arrayOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")
        val index = ((bearing + 22.5) % 360 / 45).toInt()
        return directions[index]
    }

    fun calculatePolygonAreaMeters2(polygon: List<LatLng>): Double {
        if (polygon.size < 3) return 0.0
        val R = 6371000.0
        var totalArea = 0.0
        val n = polygon.size
        for (i in 0 until n) {
            val p1 = polygon[i]
            val p2 = polygon[(i + 1) % n]
            val lon1 = Math.toRadians(p1.longitude)
            val lon2 = Math.toRadians(p2.longitude)
            val lat1 = Math.toRadians(p1.latitude)
            val lat2 = Math.toRadians(p2.latitude)
            totalArea += (lon2 - lon1) * (2.0 + sin(lat1) + sin(lat2))
        }
        totalArea = abs(totalArea * R * R / 2.0)
        return totalArea
    }

    fun calculatePerimeterMeters(polygon: List<LatLng>): Double {
        if (polygon.size < 2) return 0.0
        var perimeter = 0.0
        val n = polygon.size
        for (i in 0 until n) {
            val p1 = polygon[i]
            val p2 = polygon[(i + 1) % n]
            perimeter += calculateDistanceMeters(p1, p2)
        }
        return perimeter
    }

    fun isPolygonSelfIntersecting(polygon: List<LatLng>): Boolean {
        if (polygon.size < 4) return false
        val n = polygon.size
        for (i in 0 until n) {
            val a1 = polygon[i]
            val a2 = polygon[(i + 1) % n]
            for (j in i + 2 until n) {
                if (i == 0 && j == n - 1) continue
                val b1 = polygon[j]
                val b2 = polygon[(j + 1) % n]
                if (doLineSegmentsIntersect(a1, a2, b1, b2)) {
                    return true
                }
            }
        }
        return false
    }

    private fun doLineSegmentsIntersect(p1: LatLng, p2: LatLng, p3: LatLng, p4: LatLng): Boolean {
        fun ccw(a: LatLng, b: LatLng, c: LatLng): Boolean {
            return (c.latitude - a.latitude) * (b.longitude - a.longitude) > (b.latitude - a.latitude) * (c.longitude - a.longitude)
        }
        return (ccw(p1, p3, p4) != ccw(p2, p3, p4)) && (ccw(p1, p2, p3) != ccw(p1, p2, p4))
    }

    /**
     * Area-weighted centre of the polygon. A plain average of the corners is pulled towards
     * whichever side has more corners, which could pick the wrong ward.
     * Dump zones are small, so treating lat/lng as flat is fine for finding the centre.
     */
    fun calculatePolygonCentroid(polygon: List<LatLng>): LatLng {
        if (polygon.isEmpty()) return LatLng(0.0, 0.0)
        val origin = polygon.first() // work relative to one corner to keep precision
        var doubleArea = 0.0
        var sumLat = 0.0
        var sumLng = 0.0
        for (i in polygon.indices) {
            val p1 = polygon[i]
            val p2 = polygon[(i + 1) % polygon.size]
            val lat1 = p1.latitude - origin.latitude
            val lng1 = p1.longitude - origin.longitude
            val lat2 = p2.latitude - origin.latitude
            val lng2 = p2.longitude - origin.longitude
            val cross = lng1 * lat2 - lng2 * lat1
            doubleArea += cross
            sumLat += (lat1 + lat2) * cross
            sumLng += (lng1 + lng2) * cross
        }
        if (abs(doubleArea) < 1e-16) {
            // All corners on one line: no area, so fall back to the average.
            return LatLng(polygon.map { it.latitude }.average(), polygon.map { it.longitude }.average())
        }
        return LatLng(
            origin.latitude + sumLat / (3 * doubleArea),
            origin.longitude + sumLng / (3 * doubleArea)
        )
    }
}
