package com.ward.watch.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "wards")
data class WardEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val boundaryPolygonJson: String
)
