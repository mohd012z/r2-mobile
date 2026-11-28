package com.msa.r2mobile
import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

/** Separate database: no destructive migration of existing notes. */
class EncryptedLearning(context: Context): SQLiteOpenHelper(context.applicationContext,"repair_evidence_v55.db",null,1) {
 override fun onCreate(db: SQLiteDatabase) { db.execSQL("CREATE TABLE evidence (id TEXT PRIMARY KEY NOT NULL, payload BLOB NOT NULL)") }
 override fun onUpgrade(db: SQLiteDatabase, oldVersion:Int,newVersion:Int) { error("Explicit migration required") }
 fun saveReviewed(payload: ByteArray, reviewed: Boolean): String {
  require(reviewed && payload.isNotEmpty() && payload.size<=131072)
  val id=UUID.randomUUID().toString()
  val blob=KeystoreCore.encrypt(payload,id)
  val db=writableDatabase
  db.beginTransaction()
  try { db.rawQuery("SELECT COUNT(*) FROM evidence",null).use { it.moveToFirst(); require(it.getInt(0)<2000) }; db.insertOrThrow("evidence",null,ContentValues().apply { put("id",id); put("payload",blob) }); db.setTransactionSuccessful() } finally { db.endTransaction() }
  return id
 }
 fun read(id:String): ByteArray? {
  require(UUID.fromString(id).toString()==id)
  return readableDatabase.rawQuery("SELECT payload FROM evidence WHERE id = ?",arrayOf(id)).use { if(it.moveToFirst()) KeystoreCore.decrypt(it.getBlob(0),id) else null }
 }
}