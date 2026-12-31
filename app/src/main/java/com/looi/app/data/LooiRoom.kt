package com.looi.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val notes: String = "",
    @ColumnInfo(name = "trigger_at") val triggerAtMillis: Long,
    @ColumnInfo(name = "repeat_daily") val repeatDaily: Boolean = false,
    val spoken: Boolean = false,
    val completed: Boolean = false,
    val category: String = "geral",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "dreams")
data class DreamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val text: String,
    val mood: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val nickname: String = "",
    val relationship: String = "",
    @ColumnInfo(name = "primary_flag") val primaryFlag: Boolean = false,
    val embedding: String = "[]",
    @ColumnInfo(name = "avatar_path") val avatarPath: String = "",
    @ColumnInfo(name = "last_seen_at") val lastSeenAt: Long = 0L,
    val note: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "mood_logs")
data class MoodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mood: String,
    val note: String = "",
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "family_notes")
data class FamilyNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sender: String,
    val text: String,
    val read: Boolean = false,
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "photos")
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val path: String,
    val filter: String = "NATURAL",
    val caption: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "friendship")
data class FriendshipEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "first_met_at") val firstMetAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "total_chats") val totalChats: Int = 0,
    val pets: Int = 0,
    @ColumnInfo(name = "eye_seconds") val eyeSeconds: Int = 0,
    val jokes: Int = 0,
    val affection: Int = 0,
    val level: String = "DESCONHECIDO",
    val traits: String = "[]"
)

@Entity(tableName = "kv")
data class KvEntity(
    @PrimaryKey val key: String,
    val value: String
)

@Dao
interface LooiDao {
    @Query("SELECT * FROM reminders WHERE completed = 0 ORDER BY trigger_at ASC")
    fun activeReminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders ORDER BY trigger_at ASC")
    fun allReminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    fun reminder(id: Long): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertReminder(reminder: ReminderEntity): Long

    @Update
    fun updateReminder(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    fun deleteReminder(id: Long)

    @Query("SELECT * FROM dreams ORDER BY created_at DESC LIMIT 100")
    fun dreams(): List<DreamEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertDream(dream: DreamEntity): Long

    @Query("DELETE FROM dreams WHERE id = :id")
    fun deleteDream(id: Long)

    @Query("SELECT * FROM people ORDER BY primary_flag DESC, name ASC")
    fun people(): List<PersonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertPerson(person: PersonEntity): Long

    @Query("UPDATE people SET primary_flag = 0 WHERE primary_flag = 1")
    fun clearPrimaryPeople()

    @Query("UPDATE people SET primary_flag = 1 WHERE id = :id")
    fun markPrimaryPerson(id: Long)

    @Query("DELETE FROM people WHERE id = :id")
    fun deletePerson(id: Long)

    @Query("SELECT * FROM mood_logs ORDER BY ts DESC LIMIT :limit")
    fun moods(limit: Int): List<MoodEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertMood(mood: MoodEntity): Long

    @Query("SELECT * FROM family_notes ORDER BY ts DESC LIMIT 200")
    fun familyNotes(): List<FamilyNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertFamilyNote(note: FamilyNoteEntity): Long

    @Query("UPDATE family_notes SET read = 1 WHERE id = :id")
    fun markFamilyNoteRead(id: Long)

    @Query("DELETE FROM family_notes WHERE id = :id")
    fun deleteFamilyNote(id: Long)

    @Query("SELECT * FROM photos ORDER BY created_at DESC LIMIT 300")
    fun photos(): List<PhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertPhoto(photo: PhotoEntity): Long

    @Query("DELETE FROM photos WHERE id = :id")
    fun deletePhoto(id: Long)

    @Query("SELECT * FROM friendship WHERE id = 1 LIMIT 1")
    fun friendship(): FriendshipEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun saveFriendship(friendship: FriendshipEntity)

    @Query("SELECT value FROM kv WHERE key = :key LIMIT 1")
    fun kvGet(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun kvPut(entry: KvEntity)

    @Query("DELETE FROM kv WHERE key = :key")
    fun kvRemove(key: String)
}

@Database(
    entities = [
        ReminderEntity::class, DreamEntity::class, PersonEntity::class, MoodEntity::class,
        FamilyNoteEntity::class, PhotoEntity::class, FriendshipEntity::class, KvEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LooiRoomDatabase : RoomDatabase() {
    abstract fun dao(): LooiDao
}
