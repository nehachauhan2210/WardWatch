package com.ward.watch.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "photos")
data class PhotoEntity(
    @PrimaryKey
    val id: String,
    val inspectionId: String,
    val label: String, // BEFORE / AFTER
    val filePath: String,
    val isSynced: Boolean = false
)
