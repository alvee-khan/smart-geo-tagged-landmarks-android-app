package com.cse489.smartlandmarks.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cse489.smartlandmarks.data.LocalDatabaseHelper
import com.cse489.smartlandmarks.network.RetrofitClient
import com.cse489.smartlandmarks.network.VisitRequest
import kotlinx.coroutines.delay
import java.io.IOException

class VisitPollWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val db = LocalDatabaseHelper.getInstance(applicationContext)
        val pendingVisits = db.getPendingVisits()

        if (pendingVisits.isEmpty()) {
            return Result.success()
        }

        var hasNetworkRetry = false

        for (visit in pendingVisits) {
            var currentJobId = visit.jobId

            // 1. If queued while offline (no job_id yet), submit visit_landmark first
            if (visit.status == "OFFLINE_QUEUED" || currentJobId == null) {
                try {
                    val response = RetrofitClient.api.visitLandmark(
                        request = VisitRequest(
                            landmarkId = visit.landmarkId,
                            userLat = visit.userLat,
                            userLon = visit.userLon
                        )
                    )
                    if (response.isSuccessful && response.body() != null) {
                        currentJobId = response.body()!!.jobId
                        db.updateVisitPolling(visit.localId, currentJobId)
                    } else if (response.code() in 500..599) {
                        hasNetworkRetry = true
                        continue
                    } else {
                        db.updateVisitFailed(visit.localId, "HTTP ${response.code()}")
                        continue
                    }
                } catch (e: IOException) {
                    hasNetworkRetry = true
                    continue
                } catch (e: Exception) {
                    db.updateVisitFailed(visit.localId, e.message ?: "Request error")
                    continue
                }
            }

            // 2. Poll get_job_status until "done" or "failed"
            var resolved = false
            repeat(20) {
                try {
                    val statusRes = RetrofitClient.api.getJobStatus(jobId = currentJobId)
                    if (statusRes.isSuccessful && statusRes.body() != null) {
                        val body = statusRes.body()!!
                        when (body.status) {
                            "done" -> {
                                db.updateVisitDone(visit.localId, body.distance ?: 0.0)
                                resolved = true
                                return@repeat
                            }
                            "failed" -> {
                                db.updateVisitFailed(visit.localId, body.error ?: "Job failed")
                                resolved = true
                                return@repeat
                            }
                            "pending" -> delay(2000L)
                        }
                    } else if (statusRes.code() in 500..599) {
                        hasNetworkRetry = true
                        return@repeat
                    } else {
                        db.updateVisitFailed(visit.localId, "Poll HTTP ${statusRes.code()}")
                        resolved = true
                        return@repeat
                    }
                } catch (e: IOException) {
                    hasNetworkRetry = true
                    return@repeat
                } catch (e: Exception) {
                    db.updateVisitFailed(visit.localId, e.message ?: "Poll error")
                    resolved = true
                    return@repeat
                }
            }

            if (!resolved && !hasNetworkRetry) {
                hasNetworkRetry = true
            }
        }

        // Refresh cached landmarks so updated scores/visit_counts appear immediately
        try {
            val latest = RetrofitClient.api.getLandmarks()
            if (latest.isSuccessful && latest.body() != null) {
                db.replaceLandmarks(latest.body()!!)
            }
        } catch (_: Exception) {
            // Keep existing offline cache
        }

        return if (hasNetworkRetry) Result.retry() else Result.success()
    }
}