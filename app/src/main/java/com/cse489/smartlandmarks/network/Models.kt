package com.cse489.smartlandmarks.network

import com.google.gson.annotations.SerializedName

data class Landmark(
    val id: Int,
    val title: String,
    val lat: Double,
    val lon: Double,
    val image: String?,
    @SerializedName("is_active") val isActive: Int,
    @SerializedName("visit_count") val visitCount: Int,
    @SerializedName("avg_distance") val avgDistance: Double,
    val score: Double
)

data class CreateLandmarkResponse(
    val id: String
)

data class ActionStatusResponse(
    val status: String
)

data class VisitRequest(
    @SerializedName("landmark_id") val landmarkId: Int,
    @SerializedName("user_lat") val userLat: Double,
    @SerializedName("user_lon") val userLon: Double
)

data class VisitJobResponse(
    @SerializedName("job_id") val jobId: Int,
    val status: String,           // "pending", "done", or "failed"
    val distance: Double? = null, // Present when status == "done"
    val error: String? = null     // Present when status == "failed"
)