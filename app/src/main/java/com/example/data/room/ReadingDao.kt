package com.example.data.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingDao {
    @Query("SELECT * FROM daily_readings WHERE date = :date LIMIT 1")
    fun getReadingForDate(date: String): Flow<DailyReading?>

    @Query("SELECT * FROM daily_readings WHERE date = :date LIMIT 1")
    suspend fun getReadingByDateDirect(date: String): DailyReading?

    @Query("SELECT * FROM daily_readings WHERE isFavorite = 1 ORDER BY date DESC")
    fun getFavoriteReadings(): Flow<List<DailyReading>>

    @Query("SELECT COUNT(*) FROM daily_readings")
    fun getCachedReadingsCount(): Flow<Int>

    @Query("SELECT date FROM daily_readings")
    suspend fun getAllCachedDateCodes(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReading(reading: DailyReading)

    @Query("UPDATE daily_readings SET isFavorite = :isFavorite WHERE date = :date")
    suspend fun updateFavorite(date: String, isFavorite: Boolean)
}
