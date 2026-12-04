package com.cse489.smartlandmarks.data

import android.content.Context
import androidx.work.*
import com.cse489.smartlandmarks.network.Landmark
import com.cse489.smartlandmarks.network.RetrofitClient
import com.cse489.smartlandmarks.worker.VisitPollWorker
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit

class LandmarkRepository(private val context: Context) {

    private val db = LocalDatabaseHelper.getInstance(context)

    val landmarks: StateFlow<List<Landmark>> = db.landmarksFlow
    val visits: StateFlow<List<VisitRecord>> = db.visitsFlow
    val deletedLandmarks: StateFlow<List<DeletedLandmark>> = db.deletedLandmarksFlow

    suspend fun syncLandmarks(): Boolean {
        return try {
            val response = RetrofitClient.api.getLandmarks()
            if (response.isSuccessful && response.body() != null) {
                db.replaceLandmarks(response.body()!!)
                true
            } else {
                db.refreshFlows()
                false
            }
        } catch (e: Exception) {
            db.refreshFlows()
            false
        }
    }

    fun queueVisit(landmark: Landmark, userLat: Double, userLon: Double) {
        db.insertVisit(
            landmarkId = landmark.id,
            landmarkTitle = landmark.title,
            userLat = userLat,
            userLon = userLon,
            status = "OFFLINE_QUEUED"
        )
        enqueueSyncWorker()
    }

    fun enqueueSyncWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<VisitPollWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "landmark_visit_sync_queue",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun markAsDeleted(landmark: Landmark) {
        db.saveDeletedLandmark(landmark)
    }

    fun removeFromDeletedHistory(id: Int) {
        db.removeDeletedLandmarkHistory(id)
    }

    fun removeFromCache(id: Int) {
        db.deleteCachedLandmark(id)
    }
}