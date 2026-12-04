package ua.rienquunreve.tysha.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import ua.rienquunreve.tysha.domain.model.AlertHistoryEvent
import ua.rienquunreve.tysha.domain.model.AlertState
import ua.rienquunreve.tysha.domain.model.RegionAlertStatus
import ua.rienquunreve.tysha.domain.model.ThreatType

@Entity(
    tableName = "alert_history",
    indices = [Index(value = ["regionId", "startedAtMs"])]
)
data class AlertHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val regionId: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val threatType: String = ThreatType.AIR_RAID.name
) {
    fun toDomain(): AlertHistoryEvent = AlertHistoryEvent(
        id = id,
        regionId = regionId,
        startedAtMs = startedAtMs,
        endedAtMs = endedAtMs,
        threatType = ThreatType.entries.firstOrNull { it.name == threatType } ?: ThreatType.UNKNOWN
    )

    companion object {
        fun fromDomain(event: AlertHistoryEvent): AlertHistoryEntity = AlertHistoryEntity(
            id = event.id,
            regionId = event.regionId,
            startedAtMs = event.startedAtMs,
            endedAtMs = event.endedAtMs,
            threatType = event.threatType.name
        )
    }
}

@Entity(tableName = "cached_status")
data class CachedStatusEntity(
    @PrimaryKey val regionId: String,
    val state: String,
    val threatType: String,
    val changedAtMs: Long?,
    val details: String,
    val fetchedAtMs: Long,
    val sourceName: String
) {
    fun toDomain(): RegionAlertStatus = RegionAlertStatus(
        regionId = regionId,
        state = AlertState.entries.firstOrNull { it.name == state } ?: AlertState.CLEAR,
        threatType = ThreatType.entries.firstOrNull { it.name == threatType } ?: ThreatType.AIR_RAID,
        changedAtMs = changedAtMs,
        details = details
    )

    companion object {
        fun fromDomain(
            status: RegionAlertStatus,
            fetchedAtMs: Long,
            sourceName: String
        ): CachedStatusEntity = CachedStatusEntity(
            regionId = status.regionId,
            state = status.state.name,
            threatType = status.threatType.name,
            changedAtMs = status.changedAtMs,
            details = status.details,
            fetchedAtMs = fetchedAtMs,
            sourceName = sourceName
        )
    }
}

@Dao
interface AlertsDao {
    @Query("SELECT * FROM cached_status")
    fun observeCachedStatuses(): Flow<List<CachedStatusEntity>>

    @Query("SELECT * FROM cached_status")
    suspend fun getCachedStatuses(): List<CachedStatusEntity>

    @Query("SELECT * FROM cached_status WHERE regionId = :regionId LIMIT 1")
    suspend fun getCachedStatus(regionId: String): CachedStatusEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedStatuses(statuses: List<CachedStatusEntity>)

    @Query("DELETE FROM cached_status")
    suspend fun clearCachedStatuses()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryEvent(event: AlertHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryEvents(events: List<AlertHistoryEntity>)

    @Query(
        "SELECT * FROM alert_history " +
            "WHERE regionId = :regionId AND endedAtMs IS NULL " +
            "ORDER BY startedAtMs DESC LIMIT 1"
    )
    suspend fun getOpenHistoryEvent(regionId: String): AlertHistoryEntity?

    @Query("UPDATE alert_history SET endedAtMs = :endedAtMs WHERE id = :id")
    suspend fun closeHistoryEvent(id: Long, endedAtMs: Long)

    @Query(
        "UPDATE alert_history SET endedAtMs = :endedAtMs " +
            "WHERE regionId = :regionId AND endedAtMs IS NULL"
    )
    suspend fun closeOpenHistoryEvents(regionId: String, endedAtMs: Long)

    @Query(
        "SELECT * FROM alert_history " +
            "WHERE regionId = :regionId AND (endedAtMs IS NULL OR endedAtMs >= :sinceMs) " +
            "ORDER BY startedAtMs DESC"
    )
    suspend fun getHistoryForRegionSince(regionId: String, sinceMs: Long): List<AlertHistoryEntity>

    @Query(
        "SELECT * FROM alert_history " +
            "WHERE regionId = :regionId AND (endedAtMs IS NULL OR endedAtMs >= :sinceMs) " +
            "ORDER BY startedAtMs DESC"
    )
    fun observeHistoryForRegionSince(regionId: String, sinceMs: Long): Flow<List<AlertHistoryEntity>>

    @Query(
        "SELECT * FROM alert_history " +
            "WHERE regionId = :regionId " +
            "ORDER BY startedAtMs DESC LIMIT :limit"
    )
    suspend fun getRecentHistoryForRegion(regionId: String, limit: Int = 50): List<AlertHistoryEntity>

    @Query("SELECT * FROM alert_history ORDER BY startedAtMs DESC LIMIT :limit")
    suspend fun getRecentHistoryAll(limit: Int = 100): List<AlertHistoryEntity>

    @Query("SELECT * FROM alert_history ORDER BY startedAtMs DESC LIMIT :limit")
    fun observeAllHistory(limit: Int = 200): Flow<List<AlertHistoryEntity>>

    @Query("SELECT * FROM alert_history WHERE regionId = :regionId ORDER BY startedAtMs DESC")
    suspend fun getHistoryForRegion(regionId: String): List<AlertHistoryEntity>

    @Query("DELETE FROM alert_history WHERE endedAtMs IS NOT NULL AND endedAtMs < :olderThanMs")
    suspend fun pruneHistoryOlderThan(olderThanMs: Long)

    @Query("DELETE FROM alert_history")
    suspend fun clearHistory()
}

@Database(
    entities = [AlertHistoryEntity::class, CachedStatusEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TyshaDatabase : RoomDatabase() {
    abstract fun alertsDao(): AlertsDao

    companion object {
        private const val DB_NAME = "tysha.db"

        fun build(context: Context): TyshaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                TyshaDatabase::class.java,
                DB_NAME
            ).fallbackToDestructiveMigration().build()
    }
}
