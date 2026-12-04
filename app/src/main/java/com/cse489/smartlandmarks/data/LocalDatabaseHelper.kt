package com.cse489.smartlandmarks.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.cse489.smartlandmarks.network.Landmark
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VisitRecord(
    val localId: Long,
    val landmarkId: Int,
    val landmarkTitle: String,
    val userLat: Double,
    val userLon: Double,
    val visitTime: Long,
    val status: String, // "OFFLINE_QUEUED", "POLLING", "DONE", "FAILED"
    val jobId: Int?,
    val distance: Double?,
    val errorMsg: String?
)

data class DeletedLandmark(
    val id: Int,
    val title: String,
    val lat: Double,
    val lon: Double,
    val deletedAt: Long
)

class LocalDatabaseHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "smart_landmarks.db", null, 2) {

    companion object {
        @Volatile
        private var instance: LocalDatabaseHelper? = null

        fun getInstance(context: Context): LocalDatabaseHelper {
            return instance ?: synchronized(this) {
                instance ?: LocalDatabaseHelper(context).also { instance = it }
            }
        }
    }

    private val _landmarksFlow = MutableStateFlow<List<Landmark>>(emptyList())
    val landmarksFlow: StateFlow<List<Landmark>> = _landmarksFlow.asStateFlow()

    private val _visitsFlow = MutableStateFlow<List<VisitRecord>>(emptyList())
    val visitsFlow: StateFlow<List<VisitRecord>> = _visitsFlow.asStateFlow()

    private val _deletedLandmarksFlow = MutableStateFlow<List<DeletedLandmark>>(emptyList())
    val deletedLandmarksFlow: StateFlow<List<DeletedLandmark>> = _deletedLandmarksFlow.asStateFlow()

    init {
        refreshFlows()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE landmarks (
                id INTEGER PRIMARY KEY,
                title TEXT NOT NULL,
                lat REAL NOT NULL,
                lon REAL NOT NULL,
                image TEXT,
                is_active INTEGER NOT NULL,
                visit_count INTEGER NOT NULL,
                avg_distance REAL NOT NULL,
                score REAL NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE visits (
                local_id INTEGER PRIMARY KEY AUTOINCREMENT,
                landmark_id INTEGER NOT NULL,
                landmark_title TEXT NOT NULL,
                user_lat REAL NOT NULL,
                user_lon REAL NOT NULL,
                visit_time INTEGER NOT NULL,
                status TEXT NOT NULL,
                job_id INTEGER,
                distance REAL,
                error_msg TEXT
            )
            """.trimIndent()
        )

        createDeletedLandmarksTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createDeletedLandmarksTable(db)
        }
    }

    private fun createDeletedLandmarksTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS deleted_landmarks (
                id INTEGER PRIMARY KEY,
                title TEXT NOT NULL,
                lat REAL NOT NULL,
                lon REAL NOT NULL,
                deleted_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    fun refreshFlows() {
        _landmarksFlow.value = getAllLandmarks()
        _visitsFlow.value = getAllVisits()
        _deletedLandmarksFlow.value = getAllDeletedLandmarks()
    }

    fun replaceLandmarks(landmarks: List<Landmark>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("landmarks", null, null)
            for (item in landmarks) {
                val values = ContentValues().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("lat", item.lat)
                    put("lon", item.lon)
                    put("image", item.image)
                    put("is_active", item.isActive)
                    put("visit_count", item.visitCount)
                    put("avg_distance", item.avgDistance)
                    put("score", item.score)
                }
                db.insert("landmarks", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        refreshFlows()
    }

    fun saveDeletedLandmark(landmark: Landmark) {
        val values = ContentValues().apply {
            put("id", landmark.id)
            put("title", landmark.title)
            put("lat", landmark.lat)
            put("lon", landmark.lon)
            put("deleted_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "deleted_landmarks",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        writableDatabase.delete("landmarks", "id = ?", arrayOf(landmark.id.toString()))
        refreshFlows()
    }

    fun removeDeletedLandmarkHistory(id: Int) {
        writableDatabase.delete("deleted_landmarks", "id = ?", arrayOf(id.toString()))
        refreshFlows()
    }

    fun deleteCachedLandmark(id: Int) {
        writableDatabase.delete("landmarks", "id = ?", arrayOf(id.toString()))
        refreshFlows()
    }

    fun getAllDeletedLandmarks(): List<DeletedLandmark> {
        val list = mutableListOf<DeletedLandmark>()
        val cursor = readableDatabase.rawQuery(
            "SELECT * FROM deleted_landmarks ORDER BY deleted_at DESC",
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    DeletedLandmark(
                        id = it.getInt(it.getColumnIndexOrThrow("id")),
                        title = it.getString(it.getColumnIndexOrThrow("title")),
                        lat = it.getDouble(it.getColumnIndexOrThrow("lat")),
                        lon = it.getDouble(it.getColumnIndexOrThrow("lon")),
                        deletedAt = it.getLong(it.getColumnIndexOrThrow("deleted_at"))
                    )
                )
            }
        }
        return list
    }

    fun getAllLandmarks(): List<Landmark> {
        val list = mutableListOf<Landmark>()
        val cursor = readableDatabase.rawQuery("SELECT * FROM landmarks ORDER BY id ASC", null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    Landmark(
                        id = it.getInt(it.getColumnIndexOrThrow("id")),
                        title = it.getString(it.getColumnIndexOrThrow("title")),
                        lat = it.getDouble(it.getColumnIndexOrThrow("lat")),
                        lon = it.getDouble(it.getColumnIndexOrThrow("lon")),
                        image = it.getString(it.getColumnIndexOrThrow("image")),
                        isActive = it.getInt(it.getColumnIndexOrThrow("is_active")),
                        visitCount = it.getInt(it.getColumnIndexOrThrow("visit_count")),
                        avgDistance = it.getDouble(it.getColumnIndexOrThrow("avg_distance")),
                        score = it.getDouble(it.getColumnIndexOrThrow("score"))
                    )
                )
            }
        }
        return list
    }

    fun insertVisit(
        landmarkId: Int,
        landmarkTitle: String,
        userLat: Double,
        userLon: Double,
        status: String = "OFFLINE_QUEUED",
        jobId: Int? = null
    ): Long {
        val values = ContentValues().apply {
            put("landmark_id", landmarkId)
            put("landmark_title", landmarkTitle)
            put("user_lat", userLat)
            put("user_lon", userLon)
            put("visit_time", System.currentTimeMillis())
            put("status", status)
            if (jobId != null) put("job_id", jobId) else putNull("job_id")
            putNull("distance")
            putNull("error_msg")
        }
        val id = writableDatabase.insert("visits", null, values)
        refreshFlows()
        return id
    }

    fun updateVisitPolling(localId: Long, jobId: Int) {
        val values = ContentValues().apply {
            put("status", "POLLING")
            put("job_id", jobId)
        }
        writableDatabase.update("visits", values, "local_id = ?", arrayOf(localId.toString()))
        refreshFlows()
    }

    fun updateVisitDone(localId: Long, distance: Double) {
        val values = ContentValues().apply {
            put("status", "DONE")
            put("distance", distance)
        }
        writableDatabase.update("visits", values, "local_id = ?", arrayOf(localId.toString()))
        refreshFlows()
    }

    fun updateVisitFailed(localId: Long, errorMsg: String) {
        val values = ContentValues().apply {
            put("status", "FAILED")
            put("error_msg", errorMsg)
        }
        writableDatabase.update("visits", values, "local_id = ?", arrayOf(localId.toString()))
        refreshFlows()
    }

    fun getPendingVisits(): List<VisitRecord> {
        return getAllVisits().filter { it.status == "OFFLINE_QUEUED" || it.status == "POLLING" }
    }

    fun getAllVisits(): List<VisitRecord> {
        val list = mutableListOf<VisitRecord>()
        val cursor = readableDatabase.rawQuery(
            "SELECT * FROM visits ORDER BY visit_time DESC",
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                val jobIdIdx = it.getColumnIndexOrThrow("job_id")
                val distIdx = it.getColumnIndexOrThrow("distance")
                val errIdx = it.getColumnIndexOrThrow("error_msg")
                list.add(
                    VisitRecord(
                        localId = it.getLong(it.getColumnIndexOrThrow("local_id")),
                        landmarkId = it.getInt(it.getColumnIndexOrThrow("landmark_id")),
                        landmarkTitle = it.getString(it.getColumnIndexOrThrow("landmark_title")),
                        userLat = it.getDouble(it.getColumnIndexOrThrow("user_lat")),
                        userLon = it.getDouble(it.getColumnIndexOrThrow("user_lon")),
                        visitTime = it.getLong(it.getColumnIndexOrThrow("visit_time")),
                        status = it.getString(it.getColumnIndexOrThrow("status")),
                        jobId = if (it.isNull(jobIdIdx)) null else it.getInt(jobIdIdx),
                        distance = if (it.isNull(distIdx)) null else it.getDouble(distIdx),
                        errorMsg = if (it.isNull(errIdx)) null else it.getString(errIdx)
                    )
                )
            }
        }
        return list
    }
}