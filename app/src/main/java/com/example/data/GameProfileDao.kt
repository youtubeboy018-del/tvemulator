package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface GameProfileDao {
    @Query("SELECT * FROM game_profiles ORDER BY lastPlayedAt DESC")
    fun observeAllProfiles(): Flow<List<GameKeyProfile>>

    @Query("SELECT * FROM game_profiles")
    suspend fun getAllProfilesSnapshot(): List<GameKeyProfile>

    @Query("SELECT * FROM game_profiles WHERE packageName = :packageName LIMIT 1")
    suspend fun getProfileByPackage(packageName: String): GameKeyProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: GameKeyProfile)

    @Update
    suspend fun updateProfile(profile: GameKeyProfile)

    @Query("DELETE FROM game_profiles WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("UPDATE game_profiles SET lastPlayedAt = :timestamp WHERE packageName = :packageName")
    suspend fun touchLastPlayed(packageName: String, timestamp: Long)
}
