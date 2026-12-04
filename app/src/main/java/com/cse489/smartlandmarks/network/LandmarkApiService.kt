package com.cse489.smartlandmarks.network

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.*

interface LandmarkApiService {

    @GET("api.php")
    suspend fun getLandmarks(
        @Query("action") action: String = "get_landmarks"
    ): Response<List<Landmark>>

    @FormUrlEncoded
    @POST("api.php")
    suspend fun createLandmarkNoImage(
        @Query("action") action: String = "create_landmark",
        @Field("title") title: String,
        @Field("lat") lat: Double,
        @Field("lon") lon: Double
    ): Response<CreateLandmarkResponse>

    @POST("api.php")
    suspend fun createLandmark(
        @Query("action") action: String = "create_landmark",
        @Body body: MultipartBody
    ): Response<CreateLandmarkResponse>

    @FormUrlEncoded
    @POST("api.php")
    suspend fun deleteLandmark(
        @Query("action") action: String = "delete_landmark",
        @Field("id") id: Int
    ): Response<ActionStatusResponse>

    @FormUrlEncoded
    @POST("api.php")
    suspend fun restoreLandmark(
        @Query("action") action: String = "restore_landmark",
        @Field("id") id: Int
    ): Response<ActionStatusResponse>

    @POST("api.php")
    suspend fun visitLandmark(
        @Query("action") action: String = "visit_landmark",
        @Body request: VisitRequest
    ): Response<VisitJobResponse>

    @GET("api.php")
    suspend fun getJobStatus(
        @Query("action") action: String = "get_job_status",
        @Query("job_id") jobId: Int
    ): Response<VisitJobResponse>
}