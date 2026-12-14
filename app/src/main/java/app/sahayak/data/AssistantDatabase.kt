package app.sahayak.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Local, app-private SQLite store for data the assistant owns (notes, lists, reminders,
 * timers, relationship aliases). Plain SQLiteOpenHelper instead of Room: no annotation
 * processing, smaller APK, faster builds; migrations are explicit in [onUpgrade] and covered
 * by tests. Nothing here is backed up or synced (see data_extraction_rules.xml).
 */
class AssistantDatabase(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE list_items (id INTEGER PRIMARY KEY AUTOINCREMENT, list_name TEXT NOT NULL, text TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_list_items_name ON list_items(list_name)")
        db.execSQL("CREATE TABLE reminders (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, trigger_at INTEGER NOT NULL, rule TEXT, active INTEGER NOT NULL DEFAULT 1, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE aliases (relation TEXT PRIMARY KEY, display_name TEXT NOT NULL, phone TEXT NOT NULL, lookup_key TEXT)")
        db.execSQL("CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, intent_id TEXT NOT NULL, status TEXT NOT NULL, at INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Explicit, additive migrations go here: if (oldVersion < 2) { ... }
    }

    companion object {
        const val NAME = "assistant.db"
        const val VERSION = 1
    }
}

data class Note(val id: Long, val text: String, val createdAt: Long)
data class ListItem(val id: Long, val listName: String, val text: String, val done: Boolean)
data class Reminder(val id: Long, val text: String, val triggerAt: Long, val rule: String?, val active: Boolean)
data class RelationAlias(val relation: String, val displayName: String, val phone: String, val lookupKey: String?)

class NotesRepository(private val db: AssistantDatabase) {
    fun add(text: String, now: Long): Long = db.writableDatabase.insert("notes", null, ContentValues().apply {
        put("text", text.take(MAX_TEXT)); put("created_at", now); put("updated_at", now)
    })
    fun all(): List<Note> = db.readableDatabase.rawQuery("SELECT id, text, created_at FROM notes ORDER BY id DESC LIMIT 200", null).use { c ->
        buildList { while (c.moveToNext()) add(Note(c.getLong(0), c.getString(1), c.getLong(2))) }
    }
    fun search(q: String): List<Note> = db.readableDatabase.rawQuery(
        "SELECT id, text, created_at FROM notes WHERE text LIKE ? ESCAPE '\\' ORDER BY id DESC LIMIT 50", arrayOf("%" + escapeLike(q) + "%")).use { c ->
        buildList { while (c.moveToNext()) add(Note(c.getLong(0), c.getString(1), c.getLong(2))) }
    }
    fun change(note: Note, value: String): Boolean {
        if (value.isBlank() || value.length > 10000) return false
        val rows = db.writableDatabase.update("notes", ContentValues().apply {
            put("text", value)
            put("updated_at", System.currentTimeMillis())
        }, "id = ? AND text = ?", arrayOf(note.id.toString(), note.text))
        return rows == 1 && last()?.let { it.id == note.id && it.text == value } == true
    }
    fun last(): Note? = all().firstOrNull()
    fun delete(id: Long) = db.writableDatabase.delete("notes", "id = ?", arrayOf(id.toString()))
    fun deleteAll() = db.writableDatabase.delete("notes", null, null)
}

class ListsRepository(private val db: AssistantDatabase) {
    fun add(list: String, items: List<String>, now: Long) {
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            for (i in items.take(50)) w.insert("list_items", null, ContentValues().apply {
                put("list_name", list); put("text", i.take(200)); put("created_at", now)
            })
            w.setTransactionSuccessful()
        } finally { w.endTransaction() }
    }
    fun items(list: String, includeDone: Boolean = false): List<ListItem> = db.readableDatabase.rawQuery(
        "SELECT id, list_name, text, done FROM list_items WHERE list_name = ? ${if (includeDone) "" else "AND done = 0"} ORDER BY id", arrayOf(list)).use { c ->
        buildList { while (c.moveToNext()) add(ListItem(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) == 1)) }
    }
    fun listNames(): List<String> = db.readableDatabase.rawQuery("SELECT DISTINCT list_name FROM list_items", null).use { c ->
        buildList { while (c.moveToNext()) add(c.getString(0)) }
    }
    fun markDone(id: Long) = db.writableDatabase.update("list_items", ContentValues().apply { put("done", 1) }, "id = ?", arrayOf(id.toString()))
    fun clear(list: String) = db.writableDatabase.delete("list_items", "list_name = ?", arrayOf(list))
    fun clearAll() = db.writableDatabase.delete("list_items", null, null)
}

class RemindersRepository(private val db: AssistantDatabase) {
    fun add(text: String, triggerAt: Long, rule: String?, now: Long): Long = db.writableDatabase.insert("reminders", null, ContentValues().apply {
        put("text", text.take(MAX_TEXT)); put("trigger_at", triggerAt); put("rule", rule); put("active", 1); put("created_at", now)
    })
    fun active(): List<Reminder> = db.readableDatabase.rawQuery(
        "SELECT id, text, trigger_at, rule, active FROM reminders WHERE active = 1 ORDER BY trigger_at", null).use { c ->
        buildList { while (c.moveToNext()) add(Reminder(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), c.getInt(4) == 1)) }
    }
    fun get(id: Long): Reminder? = db.readableDatabase.rawQuery(
        "SELECT id, text, trigger_at, rule, active FROM reminders WHERE id = ?", arrayOf(id.toString())).use { c ->
        if (c.moveToFirst()) Reminder(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), c.getInt(4) == 1) else null
    }
    fun updateTrigger(id: Long, at: Long) = db.writableDatabase.update("reminders", ContentValues().apply { put("trigger_at", at) }, "id = ?", arrayOf(id.toString()))
    fun deactivate(id: Long) = db.writableDatabase.update("reminders", ContentValues().apply { put("active", 0) }, "id = ?", arrayOf(id.toString()))
    fun delete(id: Long) = db.writableDatabase.delete("reminders", "id = ?", arrayOf(id.toString()))
    fun deleteAll() = db.writableDatabase.delete("reminders", null, null)
}

class AliasRepository(private val db: AssistantDatabase) {
    fun get(relation: String): RelationAlias? = db.readableDatabase.rawQuery(
        "SELECT relation, display_name, phone, lookup_key FROM aliases WHERE relation = ?", arrayOf(relation)).use { c ->
        if (c.moveToFirst()) RelationAlias(c.getString(0), c.getString(1), c.getString(2), c.getString(3)) else null
    }
    fun all(): List<RelationAlias> = db.readableDatabase.rawQuery("SELECT relation, display_name, phone, lookup_key FROM aliases ORDER BY relation", null).use { c ->
        buildList { while (c.moveToNext()) add(RelationAlias(c.getString(0), c.getString(1), c.getString(2), c.getString(3))) }
    }
    fun set(a: RelationAlias) = db.writableDatabase.insertWithOnConflict("aliases", null, ContentValues().apply {
        put("relation", a.relation); put("display_name", a.displayName); put("phone", a.phone); put("lookup_key", a.lookupKey)
    }, SQLiteDatabase.CONFLICT_REPLACE)
    fun delete(relation: String) = db.writableDatabase.delete("aliases", "relation = ?", arrayOf(relation))
    fun deleteAll() = db.writableDatabase.delete("aliases", null, null)
}

/** Stores only which capability ran and its outcome — never what was said or to whom. */
class HistoryRepository(private val db: AssistantDatabase) {
    private val version = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val revision: kotlinx.coroutines.flow.StateFlow<Long> = version
    @Synchronized fun add(intentId: String, status: String, at: Long) {
        val w = db.writableDatabase
        w.insertOrThrow("history", null, ContentValues().apply { put("intent_id", intentId); put("status", status); put("at", at) })
        w.execSQL("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY id DESC LIMIT 100)")
        version.value++
    }
    fun recent(): List<Triple<String, String, Long>> = db.readableDatabase.rawQuery(
        "SELECT intent_id, status, at FROM history ORDER BY id DESC LIMIT 100", null).use { c ->
        buildList { while (c.moveToNext()) add(Triple(c.getString(0), c.getString(1), c.getLong(2))) }
    }
    @Synchronized fun clear() = db.writableDatabase.delete("history", null, null).also { version.value++ }
}

const val MAX_TEXT = 2000
private fun escapeLike(s: String) = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
