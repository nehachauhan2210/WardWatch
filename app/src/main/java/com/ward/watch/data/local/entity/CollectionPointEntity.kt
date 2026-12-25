package com.ward.watch.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "collection_points")
data class CollectionPointEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val type: String, // Community bin / Dump site / Transfer station
    val wardId: String,
    val wardName: String,
    val status: String, // Clean / Overflowing / Damaged
    val latitude: Double,
    val longitude: Double,
    val lastInspectionDate: String,
    @ColumnInfo(defaultValue = "0")
    val hasUnsyncedChanges: Boolean = false,
    /** Goes up by one on every edit made on this device. */
    @ColumnInfo(defaultValue = "1")
    val localVersion: Int = 1,
    /** The server version this copy is based on. 0 = the server has never seen this point. */
    @ColumnInfo(defaultValue = "1")
    val serverVersion: Int = 1
)
