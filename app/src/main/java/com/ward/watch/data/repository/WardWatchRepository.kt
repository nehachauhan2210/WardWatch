package com.ward.watch.data.repository

import com.ward.watch.data.local.SeedData
import com.ward.watch.data.local.WardWatchDao
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.DumpZoneEntity
import com.ward.watch.data.local.entity.InspectionEntity
import com.ward.watch.data.local.entity.PhotoEntity
import com.ward.watch.data.local.entity.WardEntity
import kotlinx.coroutines.flow.Flow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WardWatchRepository @Inject constructor(
    private val dao: WardWatchDao
) {
    val allWards: Flow<List<WardEntity>> = dao.getAllWards()
    val allCollectionPoints: Flow<List<CollectionPointEntity>> = dao.getAllCollectionPoints()
    val pendingSyncCount: Flow<Int> = dao.getPendingSyncCount()

    suspend fun getCollectionPointById(pointId: String): CollectionPointEntity? =
        dao.getCollectionPointById(pointId)

    suspend fun addCollectionPoint(point: CollectionPointEntity) = dao.insertCollectionPoint(point)

    suspend fun saveDumpZone(dumpZone: DumpZoneEntity) = dao.insertDumpZone(dumpZone)

    suspend fun saveInspection(
        inspection: InspectionEntity,
        photos: List<PhotoEntity>,
        dateTime: String
    ) = dao.saveInspectionWithPhotos(inspection, photos, dateTime)

    suspend fun seedIfEmpty() = dao.seedIfEmpty(SeedData.wards, SeedData.localPoints)

    /** Used on logout: removes records and photo files, then restores the demo data. */
    suspend fun clearLocalData() {
        dao.getAllPhotoPaths().forEach { File(it).delete() }
        dao.deleteEverything()
        seedIfEmpty()
    }
}
