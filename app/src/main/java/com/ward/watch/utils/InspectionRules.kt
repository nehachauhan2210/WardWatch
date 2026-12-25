package com.ward.watch.utils

import kotlin.math.ceil

/** An inspection may start only close to the point and with a trustworthy GPS fix. */
object CheckInRule {
    const val MAX_DISTANCE_METERS = 30.0
    const val MAX_ACCURACY_METERS = 20f

    data class Result(val allowed: Boolean, val message: String)

    fun evaluate(distanceMeters: Double, accuracyMeters: Float): Result {
        val nearEnough = distanceMeters <= MAX_DISTANCE_METERS
        val accurateEnough = accuracyMeters <= MAX_ACCURACY_METERS
        // Round up, so 30.4 m is shown as 31 m and never as an "allowed" 30 m.
        val distance = ceil(distanceMeters).toInt()
        val accuracy = ceil(accuracyMeters.toDouble()).toInt()

        val message = when {
            !nearEnough && !accurateEnough ->
                "You are $distance m away (max 30 m) and the GPS signal is too weak: ±$accuracy m (max ±20 m)."
            !nearEnough -> "You are $distance m away. Get within 30 m to inspect."
            !accurateEnough -> "GPS signal is too weak: ±$accuracy m. It must be ±20 m or better."
            else -> "You are $distance m away, GPS ±$accuracy m."
        }
        return Result(nearEnough && accurateEnough, message)
    }
}

/** Someone else changed the record if the server has moved on from the version we edited. */
object ConflictRule {
    fun isConflict(baseVersion: Int, currentServerVersion: Int): Boolean =
        currentServerVersion != baseVersion
}
