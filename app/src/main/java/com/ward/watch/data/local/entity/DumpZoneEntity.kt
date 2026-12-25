package com.ward.watch.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dump_zones")
data class DumpZoneEntity(
    @PrimaryKey
    val id: String,
    val polygonJson: String,
    val areaMeters: Double,
    val areaAcres: Double,
    val perimeterMeters: Double,
    val assignedWardName: String,
    val createdAt: String,
    val isSynced: Boolean = false
)
