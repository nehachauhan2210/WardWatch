package com.ward.watch.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.ward.watch.data.local.SeedData
import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.DumpZoneEntity
import com.ward.watch.data.local.entity.InspectionEntity
import com.ward.watch.data.local.entity.PhotoEntity
import com.ward.watch.utils.ConflictRule
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Mock server living inside the app. It behaves like a network: it needs a connection, is
 * slow, and sometimes fails. Its data is kept in its own file, separate from Room, so it
 * survives app restarts and logout like a real server would.
 */
@Singleton
class FakeWardServer @Inject constructor(
    @ApplicationContext private val context: Context
) : WardServer {

    private val storage = context.getSharedPreferences("mock_server", Context.MODE_PRIVATE)

    override suspend fun fetchPoints(): List<CollectionPointEntity> = request {
        storage.all.keys.filter { it.startsWith(POINT) }.mapNotNull { readPoint(it.removePrefix(POINT)) }
    }

    override suspend fun uploadPoint(point: CollectionPointEntity): PointUploadResult = request {
        val current = readPoint(point.id)
        if (current != null && ConflictRule.isConflict(point.serverVersion, current.serverVersion)) {
            PointUploadResult.Conflict(current)
        } else {
            val newVersion = (current?.serverVersion ?: 0) + 1
            writePoint(point.copy(serverVersion = newVersion))
            PointUploadResult.Accepted(newVersion)
        }
    }

    override suspend fun uploadInspection(inspection: InspectionEntity) = request {
        requireParent(POINT + inspection.pointId)
        storage.edit().putString(INSPECTION + inspection.id, inspection.pointId).apply()
    }

    override suspend fun uploadPhoto(photo: PhotoEntity) = request {
        requireParent(INSPECTION + photo.inspectionId)
        storage.edit().putString(PHOTO + photo.id, photo.inspectionId).apply()
    }

    override suspend fun uploadDumpZone(dumpZone: DumpZoneEntity) = request {
        storage.edit().putString(DUMP_ZONE + dumpZone.id, dumpZone.polygonJson).apply()
    }

    private suspend fun <T> request(handle: () -> T): T = withContext(Dispatchers.IO) {
        if (!isOnline()) throw IOException("No network. Your changes are saved on this device.")
        delay(150)
        // Fails before anything is stored, so the client can always safely retry.
        if (Random.nextInt(FAILURE_ONE_IN) == 0) throw IOException("Server timed out. Try Sync now again.")
        seedIfEmpty()
        handle()
    }

    private fun isOnline(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun requireParent(key: String) {
        if (!storage.contains(key)) throw IOException("Server rejected a record sent before its parent.")
    }

    @Synchronized
    private fun seedIfEmpty() {
        if (storage.all.isEmpty()) SeedData.serverPoints.forEach { writePoint(it) }
    }

    private fun writePoint(point: CollectionPointEntity) {
        val json = JSONObject()
            .put("name", point.name)
            .put("type", point.type)
            .put("wardId", point.wardId)
            .put("wardName", point.wardName)
            .put("status", point.status)
            .put("latitude", point.latitude)
            .put("longitude", point.longitude)
            .put("lastInspectionDate", point.lastInspectionDate)
            .put("version", point.serverVersion)
        storage.edit().putString(POINT + point.id, json.toString()).apply()
    }

    private fun readPoint(id: String): CollectionPointEntity? {
        val json = JSONObject(storage.getString(POINT + id, null) ?: return null)
        return CollectionPointEntity(
            id = id,
            name = json.getString("name"),
            type = json.getString("type"),
            wardId = json.getString("wardId"),
            wardName = json.getString("wardName"),
            status = json.getString("status"),
            latitude = json.getDouble("latitude"),
            longitude = json.getDouble("longitude"),
            lastInspectionDate = json.getString("lastInspectionDate"),
            serverVersion = json.getInt("version")
        )
    }

    private companion object {
        const val POINT = "point:"
        const val INSPECTION = "inspection:"
        const val PHOTO = "photo:"
        const val DUMP_ZONE = "dump_zone:"
        const val FAILURE_ONE_IN = 25
    }
}
