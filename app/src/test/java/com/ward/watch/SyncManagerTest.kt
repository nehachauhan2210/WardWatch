package com.ward.watch

import com.ward.watch.data.local.SeedData
import com.ward.watch.data.local.WardWatchDao
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.DumpZoneEntity
import com.ward.watch.data.local.entity.InspectionEntity
import com.ward.watch.data.local.entity.PhotoEntity
import com.ward.watch.data.local.entity.WardEntity
import com.ward.watch.data.sync.PointUploadResult
import com.ward.watch.data.sync.SyncManager
import com.ward.watch.data.sync.SyncResult
import com.ward.watch.data.sync.WardServer
import com.ward.watch.utils.ConflictRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SyncManagerTest {

    private val dao = InMemoryDao()
    private val server = TestServer()
    private val sync = SyncManager(dao, server)
    private val conflictId = SeedData.CONFLICT_POINT_ID

    @Test
    fun `new point is sent before its inspection and photo`() = runBlocking {
        dao.points["new"] = newPoint()
        dao.inspections["i1"] = inspection("i1", "new")
        dao.photos["p1"] = PhotoEntity("p1", "i1", "BEFORE", "/x.jpg")

        assertEquals(SyncResult.Success, sync.syncAll())
        assertEquals(listOf("point new", "inspection i1", "photo p1"), server.log)
        assertFalse(dao.points.getValue("new").hasUnsyncedChanges)
    }

    @Test
    fun `failure keeps the rest pending and the next sync continues`() = runBlocking {
        dao.points["new"] = newPoint()
        dao.inspections["i1"] = inspection("i1", "new")
        dao.photos["p1"] = PhotoEntity("p1", "i1", "BEFORE", "/x.jpg")

        server.failAfter = 1
        assertTrue(sync.syncAll() is SyncResult.Error)
        assertFalse(dao.inspections.getValue("i1").isSynced)

        server.failAfter = null
        assertEquals(SyncResult.Success, sync.syncAll())
        assertEquals(listOf("point new", "inspection i1", "photo p1"), server.log)
    }

    @Test
    fun `conflict is reported and changes nothing until the user chooses`() = runBlocking {
        seedConflict()
        val result = sync.syncAll() as SyncResult.ConflictsFound
        assertEquals("Clean", result.conflicts.single().local.status)
        assertEquals("Damaged", result.conflicts.single().server.status)
        assertTrue(dao.points.getValue(conflictId).hasUnsyncedChanges)
        assertEquals("Damaged", server.points.getValue(conflictId).status)
    }

    @Test
    fun `keep mine reaches the server`() = runBlocking {
        seedConflict()
        val conflict = (sync.syncAll() as SyncResult.ConflictsFound).conflicts.single()
        sync.resolveConflict(conflict, keepLocal = true)
        assertEquals(SyncResult.Success, sync.syncAll())
        assertEquals("Clean", server.points.getValue(conflictId).status)
        assertFalse(dao.points.getValue(conflictId).hasUnsyncedChanges)
    }

    @Test
    fun `take server replaces the local copy`() = runBlocking {
        seedConflict()
        val conflict = (sync.syncAll() as SyncResult.ConflictsFound).conflicts.single()
        sync.resolveConflict(conflict, keepLocal = false)
        assertEquals(SyncResult.Success, sync.syncAll())
        assertEquals("Damaged", dao.points.getValue(conflictId).status)
        assertEquals("Damaged", server.points.getValue(conflictId).status)
    }

    private fun seedConflict() {
        dao.points[conflictId] = SeedData.localPoints.first { it.id == conflictId }
        server.points[conflictId] = SeedData.serverPoints.first { it.id == conflictId }
    }

    private fun newPoint() = SeedData.localPoints.first()
        .copy(id = "new", hasUnsyncedChanges = true, serverVersion = 0)

    private fun inspection(id: String, pointId: String) =
        InspectionEntity(id, pointId, "2026-12-23 10:00", 12.9, 77.6, 5f, "Clean", 0, "")

    /** Same rules as the app's mock server, without the network. */
    private class TestServer : WardServer {
        val points = mutableMapOf<String, CollectionPointEntity>()
        val log = mutableListOf<String>()
        var failAfter: Int? = null

        private fun record(entry: String) {
            if (failAfter != null && log.size >= failAfter!!) throw IOException("offline")
            log += entry
        }

        override suspend fun fetchPoints() = points.values.toList()

        override suspend fun uploadPoint(point: CollectionPointEntity): PointUploadResult {
            val current = points[point.id]
            if (current != null && ConflictRule.isConflict(point.serverVersion, current.serverVersion)) {
                return PointUploadResult.Conflict(current)
            }
            record("point ${point.id}")
            val version = (current?.serverVersion ?: 0) + 1
            points[point.id] = point.copy(serverVersion = version, hasUnsyncedChanges = false)
            return PointUploadResult.Accepted(version)
        }

        override suspend fun uploadInspection(inspection: InspectionEntity) = record("inspection ${inspection.id}")
        override suspend fun uploadPhoto(photo: PhotoEntity) = record("photo ${photo.id}")
        override suspend fun uploadDumpZone(dumpZone: DumpZoneEntity) = record("zone ${dumpZone.id}")
    }

    /** Mirrors the SQL in WardWatchDao using maps. */
    private class InMemoryDao : WardWatchDao {
        val points = mutableMapOf<String, CollectionPointEntity>()
        val inspections = mutableMapOf<String, InspectionEntity>()
        val photos = mutableMapOf<String, PhotoEntity>()
        val zones = mutableMapOf<String, DumpZoneEntity>()

        override fun getAllWards(): Flow<List<WardEntity>> = flowOf(emptyList())
        override fun getAllCollectionPoints() = flowOf(points.values.toList())
        override fun getAllDumpZones() = flowOf(zones.values.toList())
        override fun getPendingSyncCount() = flowOf(0)
        override suspend fun getCollectionPointById(pointId: String) = points[pointId]
        override suspend fun insertWards(wards: List<WardEntity>) = Unit
        override suspend fun insertCollectionPoints(points: List<CollectionPointEntity>) =
            points.forEach { this.points[it.id] = it }
        override suspend fun insertCollectionPoint(point: CollectionPointEntity) { points[point.id] = point }
        override suspend fun insertDumpZone(dumpZone: DumpZoneEntity) { zones[dumpZone.id] = dumpZone }
        override suspend fun insertInspection(inspection: InspectionEntity) { inspections[inspection.id] = inspection }
        override suspend fun insertPhotos(photos: List<PhotoEntity>) = photos.forEach { this.photos[it.id] = it }
        override suspend fun updatePointStatus(pointId: String, newStatus: String, dateTime: String) = Unit

        override suspend fun getUnsyncedPoints() = points.values.filter { it.hasUnsyncedChanges }
        override suspend fun getInspectionsReadyToSync() =
            inspections.values.filter { !it.isSynced && (points[it.pointId]?.serverVersion ?: 0) > 0 }
        override suspend fun getPhotosReadyToSync() =
            photos.values.filter { !it.isSynced && inspections[it.inspectionId]?.isSynced == true }
        override suspend fun getUnsyncedDumpZones() = zones.values.filter { !it.isSynced }

        override suspend fun markPointSynced(pointId: String, sentLocalVersion: Int, newServerVersion: Int) {
            val point = points.getValue(pointId)
            points[pointId] = point.copy(
                serverVersion = newServerVersion,
                hasUnsyncedChanges = point.localVersion != sentLocalVersion
            )
        }
        override suspend fun setPointServerVersion(pointId: String, serverVersion: Int) {
            points[pointId] = points.getValue(pointId).copy(serverVersion = serverVersion)
        }
        override suspend fun markInspectionSynced(id: String) {
            inspections[id] = inspections.getValue(id).copy(isSynced = true)
        }
        override suspend fun markPhotoSynced(id: String) { photos[id] = photos.getValue(id).copy(isSynced = true) }
        override suspend fun markDumpZoneSynced(id: String) { zones[id] = zones.getValue(id).copy(isSynced = true) }

        override suspend fun countWards() = 0
        override suspend fun getAllPhotoPaths() = photos.values.map { it.filePath }
        override suspend fun deletePhotos() = photos.clear()
        override suspend fun deleteInspections() = inspections.clear()
        override suspend fun deleteDumpZones() = zones.clear()
        override suspend fun deleteCollectionPoints() = points.clear()
        override suspend fun deleteWards() = Unit
    }
}
