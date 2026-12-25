package com.ward.watch.data.sync

import com.ward.watch.data.local.entity.CollectionPointEntity
import com.ward.watch.data.local.entity.DumpZoneEntity
import com.ward.watch.data.local.entity.InspectionEntity
import com.ward.watch.data.local.entity.PhotoEntity

sealed class PointUploadResult {
    data class Accepted(val newVersion: Int) : PointUploadResult()
    data class Conflict(val serverPoint: CollectionPointEntity) : PointUploadResult()
}

/** The API the app syncs with. Every call throws IOException when the network fails. */
interface WardServer {
    suspend fun fetchPoints(): List<CollectionPointEntity>

    /** point.serverVersion tells the server which version the edit was based on. */
    suspend fun uploadPoint(point: CollectionPointEntity): PointUploadResult
    suspend fun uploadInspection(inspection: InspectionEntity)
    suspend fun uploadPhoto(photo: PhotoEntity)
    suspend fun uploadDumpZone(dumpZone: DumpZoneEntity)
}
