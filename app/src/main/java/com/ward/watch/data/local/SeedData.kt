package com.ward.watch.data.local

import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.WardEntity
import com.ward.watch.utils.GisUtils.LatLng
import com.ward.watch.utils.PolygonJson

/**
 * Demo data for Ahmedabad, Jaipur and Mumbai. Ward outlines are simplified rectangles,
 * not official boundaries, and the points are sample locations inside them. A unit test checks that every point is inside its ward.
 */
object SeedData {

    private data class SeedWard(val id: String, val name: String, val boundary: List<LatLng>)

    /** This point is changed by "another inspector" on the mock server. */
    const val CONFLICT_POINT_ID = "cp_2"

    private const val POINTS_PER_WARD = 6

    private val seedWards = listOf(
        // Ahmedabad
        SeedWard(
            "ward_1", "Ward 1: Maninagar, Ahmedabad",
            listOf(LatLng(23.0160, 72.5920), LatLng(23.0160, 72.6220), LatLng(22.9900, 72.6220), LatLng(22.9900, 72.5920))
        ),
        SeedWard(
            "ward_2", "Ward 2: Navrangpura, Ahmedabad",
            listOf(LatLng(23.0450, 72.5450), LatLng(23.0450, 72.5700), LatLng(23.0250, 72.5700), LatLng(23.0250, 72.5450))
        ),
        // Jaipur
        SeedWard(
            "ward_3", "Ward 3: Pink City, Jaipur",
            listOf(LatLng(26.9350, 75.8050), LatLng(26.9350, 75.8400), LatLng(26.9050, 75.8400), LatLng(26.9050, 75.8050))
        ),
        SeedWard(
            "ward_4", "Ward 4: Malviya Nagar, Jaipur",
            listOf(LatLng(26.8650, 75.7950), LatLng(26.8650, 75.8250), LatLng(26.8400, 75.8250), LatLng(26.8400, 75.7950))
        ),
        // Mumbai
        SeedWard(
            "ward_5", "Ward 5: Dadar, Mumbai",
            listOf(LatLng(19.0280, 72.8300), LatLng(19.0280, 72.8550), LatLng(19.0080, 72.8550), LatLng(19.0080, 72.8300))
        ),
        SeedWard(
            "ward_6", "Ward 6: Andheri, Mumbai",
            listOf(LatLng(19.1300, 72.8350), LatLng(19.1300, 72.8650), LatLng(19.1050, 72.8650), LatLng(19.1050, 72.8350))
        )
    )

    val boundaries: Map<String, List<LatLng>> = seedWards.associate { it.id to it.boundary }

    val wards: List<WardEntity> =
        seedWards.map { WardEntity(it.id, it.name, PolygonJson.encode(it.boundary)) }

    private val types = listOf("Community bin", "Dump site", "Transfer station")
    private val statuses = listOf("Clean", "Overflowing", "Damaged")

    /** What both the device and the server start with: version 1 of every point. */
    private val originalPoints: List<CollectionPointEntity> =
        seedWards.flatMapIndexed { wardIndex, ward ->
            (0 until POINTS_PER_WARD).map { i ->
                val number = wardIndex * POINTS_PER_WARD + i + 1
                val type = types[i % types.size]
                val location = pointInside(ward.boundary, i)
                CollectionPointEntity(
                    id = "cp_$number",
                    name = "${ward.name.substringAfter(": ").substringBefore(",")} $type ${i / types.size + 1}",
                    type = type,
                    wardId = ward.id,
                    wardName = ward.name,
                    status = statuses[(i + wardIndex) % statuses.size],
                    latitude = location.latitude,
                    longitude = location.longitude,
                    lastInspectionDate = "2026-12-%02d 10:30".format(1 + number % 15)
                )
            }
        }

    /**
     * The device copy. The conflict point already has an offline status change waiting,
     * so the conflict can be seen by pressing Sync now, without travelling to the point.
     */
    val localPoints: List<CollectionPointEntity> = originalPoints.map {
        if (it.id == CONFLICT_POINT_ID) {
            it.copy(status = "Clean", lastInspectionDate = "2026-12-19 16:40", hasUnsyncedChanges = true, localVersion = 2)
        } else {
            it
        }
    }

    /** The server copy, where another inspector has since changed the conflict point. */
    val serverPoints: List<CollectionPointEntity> = originalPoints.map {
        if (it.id == CONFLICT_POINT_ID) {
            it.copy(status = "Damaged", lastInspectionDate = "2026-12-20 09:15", serverVersion = 2)
        } else {
            it
        }
    }

    /** Spreads points along the diagonal from the first to the third corner, which lies inside these wards. */
    private fun pointInside(boundary: List<LatLng>, index: Int): LatLng {
        val share = (index + 1) / (POINTS_PER_WARD + 1.0)
        val from = boundary[0]
        val to = boundary[2]
        return LatLng(
            from.latitude + (to.latitude - from.latitude) * share,
            from.longitude + (to.longitude - from.longitude) * share
        )
    }
}
