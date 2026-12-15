package com.alexmusic.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.alexmusic.app.data.local.entity.FavoriteTrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteTrackDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(entity: FavoriteTrackEntity)

    @Delete
    suspend fun remove(entity: FavoriteTrackEntity)

    @Query("SELECT * FROM favorite_tracks ORDER BY addedAt DESC")
    fun getAll(): Flow<List<FavoriteTrackEntity>>

    @Query("SELECT * FROM favorite_tracks WHERE trackId = :trackId")
    suspend fun getById(trackId: String): FavoriteTrackEntity?

    @Query("SELECT * FROM favorite_tracks WHERE trackId = :trackId")
    fun getByIdFlow(trackId: String): Flow<FavoriteTrackEntity?>

    @Query("SELECT COUNT(*) FROM favorite_tracks")
    fun count(): Flow<Int>

    @Query("DELETE FROM favorite_tracks")
    suspend fun clear()
}
