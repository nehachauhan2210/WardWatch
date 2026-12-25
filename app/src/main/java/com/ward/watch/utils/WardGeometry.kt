package com.ward.watch.utils

import com.ward.watch.data.local.entity.WardEntity
import org.json.JSONArray

/** Polygons are stored in Room as JSON text: [[lat,lng],[lat,lng],...] */
object PolygonJson {
    fun encode(polygon: List<GisUtils.LatLng>): String =
        polygon.joinToString(prefix = "[", postfix = "]", separator = ",") {
            "[${it.latitude},${it.longitude}]"
        }

    fun decode(json: String): List<GisUtils.LatLng> {
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val corner = array.getJSONArray(i)
            GisUtils.LatLng(corner.getDouble(0), corner.getDouble(1))
        }
    }
}

/** The ward whose boundary contains [location], or null when it is outside every ward. */
fun findWardContaining(location: GisUtils.LatLng, wards: List<WardEntity>): WardEntity? =
    wards.firstOrNull { ward ->
        GisUtils.isPointInPolygon(location, PolygonJson.decode(ward.boundaryPolygonJson))
    }
