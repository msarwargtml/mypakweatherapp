package com.gadoon.pakweather.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "locations")
data class SavedLocation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val region: String,
    val lat: Double,
    val lon: Double,
    val notify: Boolean = true,
    val isGps: Boolean = false,
    val sortOrder: Int = 0,
)

/** Raw provider JSON per location and kind ("forecast", "air", "models", "climate"). */
@Entity(tableName = "cache", primaryKeys = ["locationId", "kind"])
data class CacheEntry(
    val locationId: Long,
    val kind: String,
    val json: String,
    val fetchedAt: Long,
)

@Dao
interface AppDao {
    @Query("SELECT * FROM locations ORDER BY sortOrder, id")
    fun observeLocations(): Flow<List<SavedLocation>>

    @Query("SELECT * FROM locations ORDER BY sortOrder, id")
    suspend fun allLocations(): List<SavedLocation>

    @Query("SELECT * FROM locations WHERE id = :id")
    suspend fun location(id: Long): SavedLocation?

    @Query("SELECT COUNT(*) FROM locations")
    suspend fun locationCount(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM locations")
    suspend fun maxOrder(): Int

    @Insert
    suspend fun insertLocation(l: SavedLocation): Long

    @Update
    suspend fun updateLocation(l: SavedLocation)

    @Query("DELETE FROM locations WHERE id = :id")
    suspend fun deleteLocation(id: Long)

    @Query("DELETE FROM cache WHERE locationId = :id")
    suspend fun deleteCacheFor(id: Long)

    @Query("SELECT * FROM cache WHERE locationId = :id AND kind = :kind")
    suspend fun cache(id: Long, kind: String): CacheEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCache(e: CacheEntry)
}

@Database(entities = [SavedLocation::class, CacheEntry::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "pakweather.db")
                .fallbackToDestructiveMigration()
                .build().also { inst = it }
        }
    }
}
