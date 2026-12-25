package com.ward.watch.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.DumpZoneEntity
import com.ward.watch.data.local.entity.InspectionEntity
import com.ward.watch.data.local.entity.PhotoEntity
import com.ward.watch.data.local.entity.WardEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WardWatchDao {

    // --- Reading ---

    @Query("SELECT * FROM wards ORDER BY id")
    fun getAllWards(): Flow<List<WardEntity>>

    @Query("SELECT * FROM collection_points ORDER BY wardName, name")
    fun getAllCollectionPoints(): Flow<List<CollectionPointEntity>>

    @Query("SELECT * FROM dump_zones")
    fun getAllDumpZones(): Flow<List<DumpZoneEntity>>

    @Query("SELECT * FROM collection_points WHERE id = :pointId")
    suspend fun getCollectionPointById(pointId: String): CollectionPointEntity?

    @Query(
        "SELECT (SELECT COUNT(*) FROM collection_points WHERE hasUnsyncedChanges = 1)" +
            " + (SELECT COUNT(*) FROM inspections WHERE isSynced = 0)" +
            " + (SELECT COUNT(*) FROM photos WHERE isSynced = 0)" +
            " + (SELECT COUNT(*) FROM dump_zones WHERE isSynced = 0)"
    )
    fun getPendingSyncCount(): Flow<Int>

    // --- Saving ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWards(wards: List<WardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollectionPoints(points: List<CollectionPointEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollectionPoint(point: CollectionPointEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDumpZone(dumpZone: DumpZoneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInspection(inspection: InspectionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhotos(photos: List<PhotoEntity>)

    @Query(
        "UPDATE collection_points SET status = :newStatus, lastInspectionDate = :dateTime," +
            " hasUnsyncedChanges = 1, localVersion = localVersion + 1 WHERE id = :pointId"
    )
    suspend fun updatePointStatus(pointId: String, newStatus: String, dateTime: String)

    /** All or nothing: an inspection is never stored without its photos and status change. */
    @Transaction
    suspend fun saveInspectionWithPhotos(
        inspection: InspectionEntity,
        photos: List<PhotoEntity>,
        dateTime: String
    ) {
        insertInspection(inspection)
        insertPhotos(photos)
        updatePointStatus(inspection.pointId, inspection.status, dateTime)
    }

    // --- Sync: each query only returns records whose parent is already on the server ---

    @Query("SELECT * FROM collection_points WHERE hasUnsyncedChanges = 1")
    suspend fun getUnsyncedPoints(): List<CollectionPointEntity>

    @Query(
        "SELECT i.* FROM inspections i JOIN collection_points p ON p.id = i.pointId" +
            " WHERE i.isSynced = 0 AND p.serverVersion > 0 ORDER BY i.checkInTime"
    )
    suspend fun getInspectionsReadyToSync(): List<InspectionEntity>

    @Query(
        "SELECT ph.* FROM photos ph JOIN inspections i ON i.id = ph.inspectionId" +
            " WHERE ph.isSynced = 0 AND i.isSynced = 1"
    )
    suspend fun getPhotosReadyToSync(): List<PhotoEntity>

    @Query("SELECT * FROM dump_zones WHERE isSynced = 0")
    suspend fun getUnsyncedDumpZones(): List<DumpZoneEntity>

    /**
     * Records the new server version. If the point was edited again while the upload was
     * running, localVersion has moved on and the point stays pending.
     */
    @Query(
        "UPDATE collection_points SET serverVersion = :newServerVersion," +
            " hasUnsyncedChanges = CASE WHEN localVersion = :sentLocalVersion THEN 0 ELSE 1 END" +
            " WHERE id = :pointId"
    )
    suspend fun markPointSynced(pointId: String, sentLocalVersion: Int, newServerVersion: Int)

    @Query("UPDATE collection_points SET serverVersion = :serverVersion WHERE id = :pointId")
    suspend fun setPointServerVersion(pointId: String, serverVersion: Int)

    @Query("UPDATE inspections SET isSynced = 1 WHERE id = :id")
    suspend fun markInspectionSynced(id: String)

    @Query("UPDATE photos SET isSynced = 1 WHERE id = :id")
    suspend fun markPhotoSynced(id: String)

    @Query("UPDATE dump_zones SET isSynced = 1 WHERE id = :id")
    suspend fun markDumpZoneSynced(id: String)

    // --- Seeding and logout ---

    @Query("SELECT COUNT(*) FROM wards")
    suspend fun countWards(): Int

    @Transaction
    suspend fun seedIfEmpty(wards: List<WardEntity>, points: List<CollectionPointEntity>) {
        if (countWards() > 0) return
        insertWards(wards)
        insertCollectionPoints(points)
    }

    @Query("SELECT filePath FROM photos")
    suspend fun getAllPhotoPaths(): List<String>

    @Query("DELETE FROM photos")
    suspend fun deletePhotos()

    @Query("DELETE FROM inspections")
    suspend fun deleteInspections()

    @Query("DELETE FROM dump_zones")
    suspend fun deleteDumpZones()

    @Query("DELETE FROM collection_points")
    suspend fun deleteCollectionPoints()

    @Query("DELETE FROM wards")
    suspend fun deleteWards()

    @Transaction
    suspend fun deleteEverything() {
        deletePhotos()
        deleteInspections()
        deleteDumpZones()
        deleteCollectionPoints()
        deleteWards()
    }
}
