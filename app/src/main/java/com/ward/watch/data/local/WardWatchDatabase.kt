package com.ward.watch.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.DumpZoneEntity
import com.ward.watch.data.local.entity.InspectionEntity
import com.ward.watch.data.local.entity.PhotoEntity
import com.ward.watch.data.local.entity.WardEntity

@Database(entities = [WardEntity::class, CollectionPointEntity::class, DumpZoneEntity::class, InspectionEntity::class, PhotoEntity::class], version = 4, exportSchema = false)
abstract class WardWatchDatabase : RoomDatabase() {
    abstract fun wardWatchDao(): WardWatchDao
}
