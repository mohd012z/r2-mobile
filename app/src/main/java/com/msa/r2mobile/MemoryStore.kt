package com.msa.r2mobile
import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MemoryStore(context: Context): SQLiteOpenHelper(context.applicationContext, "studio_memory.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, note TEXT NOT NULL, revision TEXT NOT NULL, evidence TEXT NOT NULL, created INTEGER NOT NULL, UNIQUE(title,note,revision,evidence))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { error("Migration required") }
    data class Note(val id: Long, val title: String, val note: String, val revision: String, val evidence: String, val created: Long)
    @Synchronized fun save(title: String, note: String, revision: String, evidence: String, reviewed: Boolean): Long {
        require(reviewed && title.isNotBlank() && title.length <= 120 && note.isNotBlank() && note.length <= 2000 && revision.length <= 128 && evidence.length <= 512)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.rawQuery("SELECT COUNT(*) FROM notes", null).use { it.moveToFirst(); require(it.getInt(0) < 2000) }
            val values = ContentValues().apply { put("title",title.trim()); put("note",note.trim()); put("revision",revision); put("evidence",evidence); put("created",System.currentTimeMillis()) }
            val id = db.insertOrThrow("notes",null,values)
            db.setTransactionSuccessful(); return id
        } finally { db.endTransaction() }
    }
    fun search(query: String): List<Note> {
        require(query.length <= 256)
        val pattern = "%" + query.replace("!","!!").replace("%","!%").replace("_","!_") + "%"
        return readableDatabase.rawQuery("SELECT id,title,note,revision,evidence,created FROM notes WHERE title LIKE ? ESCAPE '!' OR note LIKE ? ESCAPE '!' ORDER BY id DESC LIMIT 20", arrayOf(pattern,pattern)).use { c ->
            buildList { while(c.moveToNext()) add(Note(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5))) }
        }
    }
    fun remove(id: Long): Boolean = writableDatabase.delete("notes","id = ?",arrayOf(id.toString())) == 1
}
