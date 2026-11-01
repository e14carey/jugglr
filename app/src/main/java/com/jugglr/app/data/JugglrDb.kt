package com.jugglr.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks ORDER BY sortOrder, id")
    suspend fun all(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): Task?

    @Query("SELECT * FROM tasks WHERE id IN (:ids)")
    suspend fun get(ids: List<Long>): List<Task>

    @Query("SELECT * FROM tasks WHERE timerStartedAt IS NOT NULL")
    suspend fun running(): List<Task>

    @Query("SELECT * FROM tasks WHERE mode = :mode ORDER BY sortOrder, id LIMIT :limit")
    suspend fun inMode(mode: Mode, limit: Int): List<Task>

    @Query("SELECT * FROM tasks WHERE sourceRef = :ref LIMIT 1")
    suspend fun bySourceRef(ref: String): Task?

    @Query("SELECT MAX(sortOrder) FROM tasks WHERE mode = :mode")
    suspend fun maxOrder(mode: Mode): Long?

    @Query("SELECT MIN(sortOrder) FROM tasks WHERE mode = :mode")
    suspend fun minOrder(mode: Mode): Long?

    @Insert
    suspend fun insert(task: Task): Long

    @Update
    suspend fun update(tasks: List<Task>)

    @Upsert
    suspend fun upsert(tasks: List<Task>)

    @Delete
    suspend fun delete(tasks: List<Task>)

    @Query("DELETE FROM tasks WHERE id IN (:ids)")
    suspend fun deleteIds(ids: List<Long>)
}

@Database(
    entities = [Task::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // 2: Task.alarmAt
        AutoMigration(from = 2, to = 3), // 3: Task.sourceRef (llmr mail suggestions)
    ],
)
abstract class JugglrDb : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    companion object {
        fun build(context: Context): JugglrDb =
            Room.databaseBuilder(context, JugglrDb::class.java, "jugglr.db").build()
    }
}
