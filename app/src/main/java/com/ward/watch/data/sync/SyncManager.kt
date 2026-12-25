package com.ward.watch.data.sync

import com.ward.watch.data.local.WardWatchDao
import com.ward.watch.data.local.entity.CollectionPointEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class PointConflict(
    val local: CollectionPointEntity,
    val server: CollectionPointEntity
)

sealed class SyncResult {
    object Success : SyncResult()
    data class ConflictsFound(val conflicts: List<PointConflict>) : SyncResult()
    data class Error(val message: String) : SyncResult()
}

/**
 * Sends parents before children: points, then inspections, then photos. Each record is
 * marked as synced only after the server accepted it, so a sync that fails halfway simply
 * continues from there next time.
 */
@Singleton
class SyncManager @Inject constructor(
    private val dao: WardWatchDao,
    private val server: WardServer
) {
    private val mutex = Mutex() // only one sync at a time

    suspend fun syncAll(): SyncResult = mutex.withLock {
        try {
            val conflicts = pushPoints()
            // An inspection is a record of a visit. It is sent even if the point's status
            // is in conflict, because the point itself already exists on the server.
            dao.getInspectionsReadyToSync().forEach {
                server.uploadInspection(it)
                dao.markInspectionSynced(it.id)
            }
            dao.getPhotosReadyToSync().forEach {
                server.uploadPhoto(it)
                dao.markPhotoSynced(it.id)
            }
            dao.getUnsyncedDumpZones().forEach {
                server.uploadDumpZone(it)
                dao.markDumpZoneSynced(it.id)
            }
            pullPoints()

            if (conflicts.isEmpty()) SyncResult.Success else SyncResult.ConflictsFound(conflicts)
        } catch (e: IOException) {
            SyncResult.Error(e.message ?: "Sync failed")
        }
    }

    /** One conflict does not stop the other points from syncing. */
    private suspend fun pushPoints(): List<PointConflict> {
        val conflicts = mutableListOf<PointConflict>()
        for (point in dao.getUnsyncedPoints()) {
            when (val result = server.uploadPoint(point)) {
                is PointUploadResult.Accepted ->
                    dao.markPointSynced(point.id, point.localVersion, result.newVersion)
                is PointUploadResult.Conflict ->
                    conflicts += PointConflict(point, result.serverPoint)
            }
        }
        return conflicts
    }

    /** Takes other inspectors' changes, but never overwrites a point with unsynced edits. */
    private suspend fun pullPoints() {
        for (serverPoint in server.fetchPoints()) {
            val local = dao.getCollectionPointById(serverPoint.id)
            val isNewer = local == null ||
                (!local.hasUnsyncedChanges && serverPoint.serverVersion > local.serverVersion)
            if (isNewer) dao.insertCollectionPoint(serverPoint)
        }
    }

    /**
     * Keep mine: base our edit on the version the user has now seen. The point stays pending
     * and the next sync sends it; if the server changes yet again, that is a new conflict.
     * Take server's: replace the local copy.
     */
    suspend fun resolveConflict(conflict: PointConflict, keepLocal: Boolean) {
        if (keepLocal) {
            dao.setPointServerVersion(conflict.local.id, conflict.server.serverVersion)
        } else {
            dao.insertCollectionPoint(conflict.server)
        }
    }
}
