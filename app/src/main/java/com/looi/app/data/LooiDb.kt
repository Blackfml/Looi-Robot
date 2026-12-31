package com.looi.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.looi.app.model.AgendaItem
import com.looi.app.model.ChatMessage
import com.looi.app.model.DreamNote
import com.looi.app.model.FamilyNote
import com.looi.app.model.FriendshipProgress
import com.looi.app.model.MemoryFact
import com.looi.app.model.MoodLog
import com.looi.app.model.PersonProfile
import com.looi.app.model.PhotoRecord
import com.looi.app.model.Reminder
import com.looi.app.util.LooiLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import java.io.File

class LooiDb(context: Context) {

    private val appContext = context.applicationContext
    private val database: LooiRoomDatabase = Room.databaseBuilder(
        appContext, LooiRoomDatabase::class.java, "looi_room.db"
    ).allowMainThreadQueries().build()
    private val dao = database.dao()

    init {
        importLegacyOnce()
        importLegacyPrefsOnce()
    }

    @Synchronized
    private fun <T> read(block: (LooiDao) -> T): T = block(dao)

    @Synchronized
    private fun write(block: (LooiDao) -> Unit) {
        database.runInTransaction { block(dao) }
    }

    // ---------- Lembretes ----------
    fun loadReminders(includeCompleted: Boolean = false): List<Reminder> = read { d ->
        (if (includeCompleted) d.allReminders() else d.activeReminders()).map { it.toModel() }
    }

    fun loadReminder(id: Long): Reminder? = read { d -> d.reminder(id)?.toModel() }

    fun insertReminder(r: Reminder): Long {
        var id = r.id
        write { d -> id = d.insertReminder(r.toEntity()) }
        return id
    }

    fun updateReminder(r: Reminder) = write { d -> d.updateReminder(r.toEntity()) }

    fun deleteReminder(id: Long) = write { d -> d.deleteReminder(id) }

    // ---------- Sonhos ----------
    fun loadDreams(): List<DreamNote> = read { d -> d.dreams().map { DreamNote(it.id, it.text, it.mood, it.createdAt) } }

    fun addDream(text: String, mood: String = ""): DreamNote {
        val now = System.currentTimeMillis()
        val clean = text.take(1200)
        var id = 0L
        write { d -> id = d.insertDream(DreamEntity(text = clean, mood = mood, createdAt = now)) }
        return DreamNote(id, clean, mood, now)
    }

    fun deleteDream(id: Long) = write { d -> d.deleteDream(id) }

    // ---------- Pessoas ----------
    fun loadPeople(): List<PersonProfile> = read { d ->
        d.people().map { p ->
            PersonProfile(
                id = p.id, name = p.name, nickname = p.nickname, relationship = p.relationship,
                isPrimaryUser = p.primaryFlag, embedding = parseEmbedding(p.embedding),
                avatarPath = p.avatarPath, lastSeenAt = p.lastSeenAt, note = p.note
            )
        }
    }

    fun upsertPerson(p: PersonProfile): Long {
        var id = p.id
        write { d ->
            if (p.isPrimaryUser) d.clearPrimaryPeople()
            id = d.insertPerson(
                PersonEntity(
                    id = p.id, name = p.name, nickname = p.nickname, relationship = p.relationship,
                    primaryFlag = p.isPrimaryUser, embedding = JSONArray(p.embedding).toString(),
                    avatarPath = p.avatarPath, lastSeenAt = p.lastSeenAt, note = p.note
                )
            )
        }
        return id
    }

    fun deletePerson(id: Long) = write { d -> d.deletePerson(id) }

    fun setPrimaryPerson(id: Long) = write { d ->
        d.clearPrimaryPeople()
        d.markPrimaryPerson(id)
    }

    // ---------- Humor ----------
    fun loadMoods(limit: Int = 120): List<MoodLog> = read { d ->
        d.moods(limit.coerceIn(1, 500)).map { MoodLog(it.id, it.mood, it.note, it.ts) }
    }

    fun addMood(mood: String, note: String = ""): MoodLog {
        val now = System.currentTimeMillis()
        val clean = note.take(300)
        var id = 0L
        write { d -> id = d.insertMood(MoodEntity(mood = mood, note = clean, ts = now)) }
        return MoodLog(id, mood, clean, now)
    }

    // ---------- Recados da família ----------
    fun loadFamilyNotes(): List<FamilyNote> = read { d ->
        d.familyNotes().map { FamilyNote(it.id, it.sender, it.text, it.read, it.ts) }
    }

    fun addFamilyNote(sender: String, text: String): FamilyNote {
        val now = System.currentTimeMillis()
        val s = sender.trim().ifBlank { "Família" }.take(40)
        val t = text.trim().take(600)
        var id = 0L
        write { d -> id = d.insertFamilyNote(FamilyNoteEntity(sender = s, text = t, read = false, ts = now)) }
        return FamilyNote(id, s, t, false, now)
    }

    fun markFamilyNoteRead(id: Long) = write { d -> d.markFamilyNoteRead(id) }

    fun deleteFamilyNote(id: Long) = write { d -> d.deleteFamilyNote(id) }

    // ---------- Fotos ----------
    fun loadPhotos(): List<PhotoRecord> = read { d ->
        d.photos().map { PhotoRecord(it.id, it.path, it.filter, it.caption, it.createdAt) }
    }

    fun addPhoto(path: String, filter: String, caption: String): PhotoRecord {
        val now = System.currentTimeMillis()
        val clean = caption.take(160)
        var id = 0L
        write { d -> id = d.insertPhoto(PhotoEntity(path = path, filter = filter, caption = clean, createdAt = now)) }
        return PhotoRecord(id, path, filter, clean, now)
    }

    fun deletePhoto(id: Long) = write { d -> d.deletePhoto(id) }

    // ---------- Amizade ----------
    fun getFriendship(): FriendshipProgress = read { d ->
        val row = d.friendship() ?: FriendshipEntity()
        val traits = parseList(row.traits)
        val inside = parseList(d.kvGet("inside_jokes") ?: "[]")
        val nick = d.kvGet("friendship_nickname") ?: ""
        val days = (((System.currentTimeMillis() - row.firstMetAt).coerceAtLeast(0L)) / 86_400_000L).toInt() + 1
        FriendshipProgress(
            firstMetAt = row.firstMetAt, daysTogether = days, totalChats = row.totalChats,
            petsReceived = row.pets, eyeContactSeconds = row.eyeSeconds, jokesShared = row.jokes,
            affection = row.affection, level = row.level, traits = traits,
            insideJokes = inside.takeLast(6), nickname = nick
        )
    }

    fun bumpFriendship(chats: Int = 0, pets: Int = 0, eyeSec: Int = 0, jokes: Int = 0, affection: Int = 0): FriendshipProgress {
        val now = System.currentTimeMillis()
        write { d ->
            val old = d.friendship() ?: FriendshipEntity(firstMetAt = now)
            val nc = old.totalChats + chats
            val np = old.pets + pets
            val ne = old.eyeSeconds + eyeSec
            val nj = old.jokes + jokes
            val na = old.affection + affection
            val days = (((now - old.firstMetAt).coerceAtLeast(0L)) / 86_400_000L).toInt() + 1
            val level = FriendshipProgress.levelFor(nc, np.coerceAtLeast(na / 10), days)
            d.saveFriendship(old.copy(totalChats = nc, pets = np, eyeSeconds = ne, jokes = nj, affection = na, level = level))
        }
        return getFriendship()
    }

    fun addTrait(trait: String): FriendshipProgress {
        val p = getFriendship()
        if (trait in p.traits) return p
        val updated = (p.traits + trait).takeLast(12)
        write { d ->
            val old = d.friendship() ?: FriendshipEntity()
            d.saveFriendship(old.copy(traits = JSONArray(updated).toString()))
        }
        return getFriendship()
    }

    fun addInsideJoke(text: String): FriendshipProgress {
        val p = getFriendship()
        if (p.insideJokes.any { it.equals(text, true) }) return p
        val updated = (p.insideJokes + text.take(90)).takeLast(6)
        write { d -> d.kvPut(KvEntity("inside_jokes", JSONArray(updated).toString())) }
        return getFriendship()
    }

    fun setNickname(nick: String): FriendshipProgress {
        write { d -> d.kvPut(KvEntity("friendship_nickname", nick.trim().take(30))) }
        return getFriendship()
    }

    fun kvGet(key: String): String? = read { d -> d.kvGet(key) }
    fun kvPut(key: String, value: String) = write { d -> d.kvPut(KvEntity(key, value)) }

    fun loadFacts(): List<MemoryFact> {
        val fromDb = BrainCodec.parseFacts(kvGet(KV_FACTS))
        if (fromDb.isNotEmpty()) return fromDb
        val legacyRaw = kvGet(KV_LEGACY_MEMORIES) ?: return emptyList()
        val migrated = BrainCodec.legacyMemoriesToFacts(legacyRaw)
        if (migrated.isNotEmpty()) {
            write { d ->
                d.kvPut(KvEntity(KV_FACTS, BrainCodec.encodeFacts(migrated)))
                d.kvRemove(KV_LEGACY_MEMORIES)
            }
        }
        return migrated
    }

    fun saveFacts(facts: List<MemoryFact>) = kvPut(KV_FACTS, BrainCodec.encodeFacts(facts))

    fun loadConversation(): List<ChatMessage> = BrainCodec.parseConversation(kvGet(KV_CONVERSATION))

    fun saveConversation(messages: List<ChatMessage>) =
        kvPut(KV_CONVERSATION, BrainCodec.encodeConversation(messages.takeLast(BrainCodec.MAX_STORED_MESSAGES)))

    fun clearConversation() = write { d -> d.kvRemove(KV_CONVERSATION) }

    fun loadAgenda(): List<AgendaItem> = BrainCodec.parseAgenda(kvGet(KV_AGENDA))

    fun saveAgenda(items: List<AgendaItem>) = kvPut(KV_AGENDA, BrainCodec.encodeAgenda(items))

    fun close() {
        if (database.isOpen) database.close()
    }

    private fun importLegacyPrefsOnce() {
        if (dao.kvGet(KEY_LEGACY_PREFS_IMPORTED) != null) return
        val brain = appContext.getSharedPreferences(PREFS_BRAIN, Context.MODE_PRIVATE)
        val memory = appContext.getSharedPreferences(PREFS_MEMORY, Context.MODE_PRIVATE)
        runCatching {
            database.runInTransaction {
                copyLegacyPreference(brain, "facts_json", KV_FACTS)
                copyLegacyPreference(brain, "conversation_json", KV_CONVERSATION)
                copyLegacyPreference(memory, "agenda_json", KV_AGENDA)
                copyLegacyPreference(memory, "memories_json", KV_LEGACY_MEMORIES)
                dao.kvPut(KvEntity(KEY_LEGACY_PREFS_IMPORTED, "1"))
            }
            brain.edit().clear().apply()
            memory.edit().clear().apply()
            LooiLog.i("LooiDb", "Preferências legadas de memória/conversa migradas para o Room")
        }.onFailure { error ->
            LooiLog.e("LooiDb", "Falha ao migrar preferências legadas", error)
        }
    }

    private fun copyLegacyPreference(
        prefs: android.content.SharedPreferences,
        sourceKey: String,
        targetKey: String
    ) {
        val raw = prefs.getString(sourceKey, null)
        if (!raw.isNullOrBlank() && dao.kvGet(targetKey) == null) {
            dao.kvPut(KvEntity(targetKey, raw))
        }
    }

    private fun importLegacyOnce() {
        if (dao.kvGet(KEY_LEGACY_IMPORTED) != null) return
        val legacyFile: File = appContext.getDatabasePath("looi_v3.db")
        if (!legacyFile.exists()) {
            dao.kvPut(KvEntity(KEY_LEGACY_IMPORTED, "1"))
            return
        }
        runCatching {
            val legacy = SQLiteDatabase.openDatabase(legacyFile.path, null, SQLiteDatabase.OPEN_READONLY)
            legacy.use { db ->
                database.runInTransaction {
                    importTable(db, "reminders") { c ->
                        dao.insertReminder(
                            ReminderEntity(
                                id = c.getLong(c.getColumnIndexOrThrow("id")),
                                title = c.getString(c.getColumnIndexOrThrow("title")),
                                notes = c.getString(c.getColumnIndexOrThrow("notes")) ?: "",
                                triggerAtMillis = c.getLong(c.getColumnIndexOrThrow("trigger_at")),
                                repeatDaily = c.getInt(c.getColumnIndexOrThrow("repeat_daily")) != 0,
                                spoken = c.getInt(c.getColumnIndexOrThrow("spoken")) != 0,
                                completed = c.getInt(c.getColumnIndexOrThrow("completed")) != 0,
                                category = c.getString(c.getColumnIndexOrThrow("category")) ?: "geral",
                                createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                            )
                        )
                    }
                    importTable(db, "dreams") { c ->
                        dao.insertDream(
                            DreamEntity(
                                id = c.getLong(c.getColumnIndexOrThrow("id")),
                                text = c.getString(c.getColumnIndexOrThrow("text")),
                                mood = c.getString(c.getColumnIndexOrThrow("mood")) ?: "",
                                createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                            )
                        )
                    }
                    importTable(db, "people") { c ->
                        dao.insertPerson(
                            PersonEntity(
                                id = c.getLong(c.getColumnIndexOrThrow("id")),
                                name = c.getString(c.getColumnIndexOrThrow("name")),
                                nickname = c.getString(c.getColumnIndexOrThrow("nickname")) ?: "",
                                relationship = c.getString(c.getColumnIndexOrThrow("relationship")) ?: "",
                                primaryFlag = c.getInt(c.getColumnIndexOrThrow("primary_flag")) != 0,
                                embedding = c.getString(c.getColumnIndexOrThrow("embedding")) ?: "[]",
                                avatarPath = c.getString(c.getColumnIndexOrThrow("avatar_path")) ?: "",
                                lastSeenAt = c.getLong(c.getColumnIndexOrThrow("last_seen_at")),
                                note = c.getString(c.getColumnIndexOrThrow("note")) ?: "",
                                createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                            )
                        )
                    }
                    importTable(db, "mood_logs") { c ->
                        dao.insertMood(
                            MoodEntity(
                                id = c.getLong(c.getColumnIndexOrThrow("id")),
                                mood = c.getString(c.getColumnIndexOrThrow("mood")),
                                note = c.getString(c.getColumnIndexOrThrow("note")) ?: "",
                                ts = c.getLong(c.getColumnIndexOrThrow("ts"))
                            )
                        )
                    }
                    importTable(db, "family_notes") { c ->
                        dao.insertFamilyNote(
                            FamilyNoteEntity(
                                id = c.getLong(c.getColumnIndexOrThrow("id")),
                                sender = c.getString(c.getColumnIndexOrThrow("sender")),
                                text = c.getString(c.getColumnIndexOrThrow("text")),
                                read = c.getInt(c.getColumnIndexOrThrow("read")) != 0,
                                ts = c.getLong(c.getColumnIndexOrThrow("ts"))
                            )
                        )
                    }
                    importTable(db, "photos") { c ->
                        dao.insertPhoto(
                            PhotoEntity(
                                id = c.getLong(c.getColumnIndexOrThrow("id")),
                                path = c.getString(c.getColumnIndexOrThrow("path")),
                                filter = c.getString(c.getColumnIndexOrThrow("filter")) ?: "NATURAL",
                                caption = c.getString(c.getColumnIndexOrThrow("caption")) ?: "",
                                createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                            )
                        )
                    }
                    importTable(db, "friendship") { c ->
                        dao.saveFriendship(
                            FriendshipEntity(
                                id = 1,
                                firstMetAt = c.getLong(c.getColumnIndexOrThrow("first_met_at")),
                                totalChats = c.getInt(c.getColumnIndexOrThrow("total_chats")),
                                pets = c.getInt(c.getColumnIndexOrThrow("pets")),
                                eyeSeconds = c.getInt(c.getColumnIndexOrThrow("eye_seconds")),
                                jokes = c.getInt(c.getColumnIndexOrThrow("jokes")),
                                affection = c.getInt(c.getColumnIndexOrThrow("affection")),
                                level = c.getString(c.getColumnIndexOrThrow("level")) ?: "DESCONHECIDO",
                                traits = c.getString(c.getColumnIndexOrThrow("traits")) ?: "[]"
                            )
                        )
                    }
                    importTable(db, "kv") { c ->
                        dao.kvPut(
                            KvEntity(
                                key = c.getString(c.getColumnIndexOrThrow("key")),
                                value = c.getString(c.getColumnIndexOrThrow("value"))
                            )
                        )
                    }
                    dao.kvPut(KvEntity(KEY_LEGACY_IMPORTED, "1"))
                }
            }
        }.onFailure { error ->
            LooiLog.e("LooiDb", "Falha ao importar banco legado looi_v3.db", error)
        }
    }

    private fun importTable(db: SQLiteDatabase, table: String, importRow: (android.database.Cursor) -> Unit) {
        db.rawQuery("SELECT * FROM $table", null).use { c ->
            while (c.moveToNext()) importRow(c)
        }
    }

    private fun Reminder.toEntity() = ReminderEntity(
        id = id, title = title, notes = notes, triggerAtMillis = triggerAtMillis,
        repeatDaily = repeatDaily, spoken = spoken, completed = completed,
        category = category, createdAt = createdAt
    )

    private fun ReminderEntity.toModel() = Reminder(
        id = id, title = title, notes = notes, triggerAtMillis = triggerAtMillis,
        repeatDaily = repeatDaily, spoken = spoken, completed = completed,
        category = category, createdAt = createdAt
    )

    private fun parseEmbedding(raw: String): List<Float> = try {
        val a = JSONArray(raw)
        (0 until a.length()).map { a.optDouble(it, 0.0).toFloat() }
    } catch (_: Exception) { emptyList() }

    private fun parseList(raw: String): List<String> = try {
        val a = JSONArray(raw)
        (0 until a.length()).mapNotNull { a.optString(it, "").takeIf { s -> s.isNotBlank() } }
    } catch (_: Exception) { emptyList() }

    companion object {
        private const val PREFS_BRAIN = "looi_brain"
        private const val PREFS_MEMORY = "looi_memory"
        private const val KV_FACTS = "facts_json"
        private const val KV_CONVERSATION = "conversation_json"
        private const val KV_AGENDA = "agenda_json"
        private const val KV_LEGACY_MEMORIES = "legacy_memories_json"
        private const val KEY_LEGACY_IMPORTED = "legacy_v3_imported"
        private const val KEY_LEGACY_PREFS_IMPORTED = "legacy_prefs_imported_v1"
    }
}
