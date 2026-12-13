package com.gojo.assistant.data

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "memories")
data class MemoryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val kind: String = "note",
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val triggerAt: Long,
    val repeatDaily: Boolean = false,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "drafts")
data class ContentDraft(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val title: String,
    val body: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY id ASC")
    fun all(): Flow<List<ChatMessage>>

    @Query("SELECT * FROM messages ORDER BY id DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<ChatMessage>

    @Insert
    suspend fun insert(message: ChatMessage): Long

    @Query("DELETE FROM messages")
    suspend fun clear()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY pinned DESC, id DESC")
    fun all(): Flow<List<MemoryItem>>

    @Query("SELECT * FROM memories ORDER BY pinned DESC, id DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<MemoryItem>

    @Query("SELECT * FROM memories WHERE text LIKE '%' || :q || '%' ORDER BY id DESC LIMIT 50")
    suspend fun search(q: String): List<MemoryItem>

    @Insert
    suspend fun insert(item: MemoryItem): Long

    @Query("UPDATE memories SET text = :text WHERE id = :id")
    suspend fun update(id: Long, text: String)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM memories")
    suspend fun clear()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE done = 0 ORDER BY triggerAt ASC")
    fun pending(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders ORDER BY triggerAt DESC")
    fun all(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun byId(id: Long): Reminder?

    @Query("SELECT * FROM reminders WHERE done = 0 AND triggerAt <= :now ORDER BY triggerAt ASC")
    suspend fun due(now: Long): List<Reminder>

    @Query("SELECT * FROM reminders WHERE done = 0")
    suspend fun allPending(): List<Reminder>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: Reminder): Long

    @Query("UPDATE reminders SET done = 1 WHERE id = :id")
    suspend fun markDone(id: Long)

    @Query("UPDATE reminders SET triggerAt = :at WHERE id = :id")
    suspend fun reschedule(id: Long, at: Long)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: Long)
}

/** Someone the user introduced by name, with a locally stored reference photo. */
@Entity(tableName = "people")
data class Person(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val photoBase64: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** What GOJO saw or was told, kept locally so it can recall later. */
@Entity(tableName = "observations")
data class Observation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val summary: String,
    val kind: String = "vision",
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface PersonDao {
    @Query("SELECT * FROM people ORDER BY id DESC")
    fun all(): Flow<List<Person>>

    @Query("SELECT * FROM people ORDER BY id DESC")
    suspend fun allOnce(): List<Person>

    @Insert
    suspend fun insert(person: Person): Long

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ObservationDao {
    @Query("SELECT * FROM observations ORDER BY id DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<Observation>>

    @Query("SELECT * FROM observations ORDER BY id DESC LIMIT :limit")
    suspend fun recentOnce(limit: Int): List<Observation>

    @Query("SELECT * FROM observations WHERE summary LIKE '%' || :q || '%' ORDER BY id DESC LIMIT 20")
    suspend fun search(q: String): List<Observation>

    @Insert
    suspend fun insert(observation: Observation): Long

    @Query("DELETE FROM observations WHERE id NOT IN (SELECT id FROM observations ORDER BY id DESC LIMIT :keep)")
    suspend fun prune(keep: Int)

    @Query("DELETE FROM observations")
    suspend fun clear()

    @Query("DELETE FROM observations WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM drafts ORDER BY id DESC")
    fun all(): Flow<List<ContentDraft>>

    @Insert
    suspend fun insert(draft: ContentDraft): Long

    @Query("DELETE FROM drafts WHERE id = :id")
    suspend fun delete(id: Long)
}

@Database(
    entities = [
        ChatMessage::class, MemoryItem::class, Reminder::class, ContentDraft::class,
        Person::class, Observation::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class GojoDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun reminderDao(): ReminderDao
    abstract fun draftDao(): DraftDao
    abstract fun personDao(): PersonDao
    abstract fun observationDao(): ObservationDao

    companion object {
        fun build(context: Context): GojoDatabase =
            Room.databaseBuilder(context.applicationContext, GojoDatabase::class.java, "gojo.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
