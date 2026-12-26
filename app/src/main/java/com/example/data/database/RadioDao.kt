package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RadioDao {
    @Query("SELECT * FROM radio_stations WHERE isSubscribed = 1 ORDER BY createdAt DESC")
    fun getSubscribedRadios(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations ORDER BY name ASC")
    fun getAllRadios(): Flow<List<RadioStationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRadio(radio: RadioStationEntity)

    @Query("UPDATE radio_stations SET isSubscribed = :subscribed WHERE id = :id")
    suspend fun updateSubscription(id: String, subscribed: Boolean)

    @Delete
    suspend fun deleteRadio(radio: RadioStationEntity)

    @Query("SELECT COUNT(*) FROM radio_stations")
    suspend fun getRadioCount(): Int

    @Query("SELECT * FROM scheduled_recordings WHERE isCompleted = 0 ORDER BY startTimeMs ASC")
    fun getPendingRecordings(): Flow<List<ScheduledRecordingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduledRecording(recording: ScheduledRecordingEntity)

    @Query("UPDATE scheduled_recordings SET isCompleted = 1 WHERE id = :id")
    suspend fun markRecordingAsCompleted(id: String)

    @Delete
    suspend fun deleteScheduledRecording(recording: ScheduledRecordingEntity)
}
