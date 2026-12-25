package com.ward.watch.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "inspections")
data class InspectionEntity(
    @PrimaryKey
    val id: String,
    val pointId: String,
    val checkInTime: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val status: String, // Clean / Overflowing / Damaged
    val fillLevel: Int, // 0, 25, 50, 75, 100
    val notes: String,
    val isSynced: Boolean = false
)
