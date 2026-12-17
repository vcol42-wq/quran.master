package com.sabah.bikhushue

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.util.regex.Pattern
import java.util.zip.ZipInputStream

class HadithDatabaseHelper(private val context: Context) {

    companion object {
        private const val TAG = "HadithDbHelper"
        const val DATABASE_NAME = "hadiths.db"

        const val TABLE_HADITHS = "hadiths"
        const val TABLE_HADITHS_FTS = "hadiths_fts"
        const val TABLE_BOOKS = "books"
        const val TABLE_CHAPTERS = "chapters"

        const val MIN_DB_SIZE = 50_000_000L // 50 MB

        @Volatile
        private var cachedDb: SQLiteDatabase? = null

        fun closeDatabase() {
            try {
                cachedDb?.close()
            } catch (_: Exception) {}
            cachedDb = null
        }

        fun getDatabaseFile(context: Context): File {
            val standard = context.getDatabasePath(DATABASE_NAME)
            if (standard.exists() && standard.length() > MIN_DB_SIZE) {
                return standard
            }
            val alt1 = File(context.filesDir, DATABASE_NAME)
            if (alt1.exists() && alt1.length() > MIN_DB_SIZE) return alt1
            val alt2 = File(context.filesDir, "databases/$DATABASE_NAME")
            if (alt2.exists() && alt2.length() > MIN_DB_SIZE) return alt2
            val ext = context.getExternalFilesDir(null)?.let { File(it, DATABASE_NAME) }
            if (ext != null && ext.exists() && ext.length() > MIN_DB_SIZE) return ext
            return standard
        }

        private val DIACRITICS_PATTERN = Pattern.compile("[\u064B-\u0652\u0651\u0653-\u0655\u0670\u0640]")

        fun normalizeArabic(text: String?): String {
            if (text.isNullOrEmpty()) return ""
            var clean = DIACRITICS_PATTERN.matcher(text).replaceAll("")
            clean = clean.replace('أ', 'ا')
                .replace('إ', 'ا')
                .replace('آ', 'ا')
                .replace('ٱ', 'ا')
                .replace('ة', 'ه')
                .replace('ى', 'ي')
                .replace('ؤ', 'ء')
                .replace('ئ', 'ء')
                .replace(Regex("[\\p{Punct}&&[^@]]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return clean
        }
    }

    private fun getDb(): SQLiteDatabase? {
        val existing = cachedDb
        if (existing != null && existing.isOpen) {
            return existing
        }

        synchronized(HadithDatabaseHelper::class.java) {
            val doubleCheck = cachedDb
            if (doubleCheck != null && doubleCheck.isOpen) {
                return doubleCheck
            }

            var dbFile = getDatabaseFile(context)
            if (!dbFile.exists() || dbFile.length() < MIN_DB_SIZE) {
                if (!extractFromAssetsIfAvailable()) {
                    return null
                }
                dbFile = getDatabaseFile(context)
            }

            return try {
                val db = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
                cachedDb = db
                Log.d(TAG, "Successfully opened Hadith DB at: ${dbFile.absolutePath} (size=${dbFile.length()} bytes)")
                cachedDb
            } catch (e: Exception) {
                Log.e(TAG, "Error opening hadiths database at ${dbFile.absolutePath}: ${e.message}", e)
                null
            }
        }
    }

    fun isDatabaseReady(): Boolean {
        val dbFile = getDatabaseFile(context)
        if (dbFile.exists() && dbFile.length() > MIN_DB_SIZE) {
            return true
        }
        return extractFromAssetsIfAvailable()
    }

    fun extractFromAssetsIfAvailable(): Boolean {
        val dbFile = context.getDatabasePath(DATABASE_NAME)
        if (dbFile.exists() && dbFile.length() > MIN_DB_SIZE) return true

        val dbDir = dbFile.parentFile
        if (dbDir != null && !dbDir.exists()) {
            dbDir.mkdirs()
        }

        // 1. Try opening hadiths.db directly from assets
        try {
            context.assets.open("hadiths.db").use { input ->
                Log.d(TAG, "Found hadiths.db in assets, copying...")
                closeDatabase()
                val tempFile = File(dbDir, "hadiths_temp.db")
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(512 * 1024)
                    var len: Int
                    while (input.read(buffer).also { len = it } != -1) {
                        output.write(buffer, 0, len)
                    }
                    output.flush()
                }
                if (tempFile.exists() && tempFile.length() > MIN_DB_SIZE) {
                    if (dbFile.exists()) dbFile.delete()
                    tempFile.renameTo(dbFile)
                    Log.d(TAG, "Successfully extracted hadiths.db from assets to ${dbFile.absolutePath}")
                    return true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct hadiths.db asset copy failed: ${e.message}")
        }

        // 2. Try opening hadiths.db.zip from assets
        try {
            context.assets.open("hadiths.db.zip").use { input ->
                Log.d(TAG, "Found hadiths.db.zip in assets, unzipping...")
                closeDatabase()
                val tempFile = File(dbDir, "hadiths_temp.db")
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val entryName = entry.name.lowercase()
                        if (!entry.isDirectory && (entryName.endsWith(".db") || entryName.endsWith(".sqlite") || entryName.contains("hadiths"))) {
                            FileOutputStream(tempFile).use { fos ->
                                val buffer = ByteArray(512 * 1024)
                                var len: Int
                                while (zis.read(buffer).also { len = it } != -1) {
                                    fos.write(buffer, 0, len)
                                }
                                fos.flush()
                            }
                            if (tempFile.exists() && tempFile.length() > MIN_DB_SIZE) {
                                if (dbFile.exists()) dbFile.delete()
                                tempFile.renameTo(dbFile)
                                Log.d(TAG, "Successfully extracted hadiths.db.zip to ${dbFile.absolutePath}")
                                return true
                            }
                        }
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting hadiths.db.zip from assets: ${e.message}", e)
        }

        return dbFile.exists() && dbFile.length() > MIN_DB_SIZE
    }

    fun getBooks(): List<HadithBook> {
        val list = mutableListOf<HadithBook>()
        val db = getDb() ?: return list

        try {
            val cursor = db.rawQuery("SELECT id, title_ar, title_en, author_ar, author_en, length FROM $TABLE_BOOKS ORDER BY id ASC", null)
            cursor.use {
                while (it.moveToNext()) {
                    list.add(
                        HadithBook(
                            id = it.getInt(0),
                            titleAr = it.getString(1) ?: "",
                            titleEn = it.getString(2) ?: "",
                            authorAr = it.getString(3) ?: "",
                            authorEn = it.getString(4) ?: "",
                            length = it.getInt(5)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching books: ${e.message}", e)
        }
        return list
    }

    fun searchHadiths(query: String, bookId: Int? = null, limit: Int = 100): List<HadithItem> {
        val list = mutableListOf<HadithItem>()
        val db = getDb() ?: return list

        val cleanQuery = normalizeArabic(query)
        if (cleanQuery.isEmpty()) {
            return if (bookId != null && bookId > 0) {
                getHadithsByBook(bookId, offset = 0, limit = limit)
            } else {
                getAllHadithsSample(limit)
            }
        }

        try {
            // 1. Try Fast FTS5 Search First
            var cursor: Cursor? = null
            try {
                val tokens = cleanQuery.split("\\s+".toRegex()).filter { it.isNotBlank() }
                val ftsMatchArg = if (tokens.isNotEmpty()) tokens.joinToString(" ") { "$it*" } else "$cleanQuery*"

                val ftsQuery = if (bookId != null && bookId > 0) {
                    "SELECT h.* FROM $TABLE_HADITHS_FTS f JOIN $TABLE_HADITHS h ON f.rowid = h.id WHERE $TABLE_HADITHS_FTS MATCH ? AND h.book_id = ? LIMIT ?"
                } else {
                    "SELECT h.* FROM $TABLE_HADITHS_FTS f JOIN $TABLE_HADITHS h ON f.rowid = h.id WHERE $TABLE_HADITHS_FTS MATCH ? LIMIT ?"
                }

                val args = if (bookId != null && bookId > 0) {
                    arrayOf(ftsMatchArg, bookId.toString(), limit.toString())
                } else {
                    arrayOf(ftsMatchArg, limit.toString())
                }

                cursor = db.rawQuery(ftsQuery, args)
            } catch (eFts: Exception) {
                Log.w(TAG, "FTS query fallback: ${eFts.message}")
            }

            // 2. Fallback to LIKE if FTS produced 0 results or had query syntax exception
            if (cursor == null || cursor.count == 0) {
                cursor?.close()
                val likeQuery = if (bookId != null && bookId > 0) {
                    "SELECT * FROM $TABLE_HADITHS WHERE (arabic_clean LIKE ? OR arabic_text LIKE ?) AND book_id = ? ORDER BY hadith_number ASC, id ASC LIMIT ?"
                } else {
                    "SELECT * FROM $TABLE_HADITHS WHERE (arabic_clean LIKE ? OR arabic_text LIKE ?) ORDER BY book_id ASC, hadith_number ASC, id ASC LIMIT ?"
                }

                val pattern = "%$cleanQuery%"
                val rawPattern = "%$query%"
                val likeArgs = if (bookId != null && bookId > 0) {
                    arrayOf(pattern, rawPattern, bookId.toString(), limit.toString())
                } else {
                    arrayOf(pattern, rawPattern, limit.toString())
                }

                cursor = db.rawQuery(likeQuery, likeArgs)
            }

            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToHadithItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error searching hadiths: ${e.message}", e)
        }

        return list
    }

    fun getHadithsByBook(bookId: Int, offset: Int = 0, limit: Int = 50): List<HadithItem> {
        val list = mutableListOf<HadithItem>()
        val db = getDb() ?: return list

        try {
            val cursor = db.rawQuery(
                "SELECT * FROM $TABLE_HADITHS WHERE book_id = ? ORDER BY hadith_number ASC, id ASC LIMIT ? OFFSET ?",
                arrayOf(bookId.toString(), limit.toString(), offset.toString())
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToHadithItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching hadiths for book $bookId: ${e.message}", e)
        }
        return list
    }

    fun getHadithOffsetInBook(bookId: Int, hadithNumber: Int): Int {
        val db = getDb() ?: return 0
        try {
            val cursor = db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_HADITHS WHERE book_id = ? AND hadith_number < ?",
                arrayOf(bookId.toString(), hadithNumber.toString())
            )
            cursor.use {
                if (it.moveToFirst()) return it.getInt(0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting hadith offset: ${e.message}", e)
        }
        return 0
    }

    fun getAllHadithsSample(limit: Int = 50, offset: Int = 0): List<HadithItem> {
        val list = mutableListOf<HadithItem>()
        val db = getDb() ?: return list

        try {
            val cursor = db.rawQuery(
                "SELECT * FROM $TABLE_HADITHS ORDER BY book_id ASC, hadith_number ASC, id ASC LIMIT ? OFFSET ?",
                arrayOf(limit.toString(), offset.toString())
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToHadithItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching sample hadiths: ${e.message}", e)
        }
        return list
    }

    fun getHadithByNumber(bookId: Int, hadithNumber: Int): HadithItem? {
        val db = getDb() ?: return null
        try {
            val cursor = db.rawQuery(
                "SELECT * FROM $TABLE_HADITHS WHERE book_id = ? AND hadith_number = ? LIMIT 1",
                arrayOf(bookId.toString(), hadithNumber.toString())
            )
            cursor.use {
                if (it.moveToNext()) {
                    return cursorToHadithItem(it)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting hadith by number: ${e.message}", e)
        }
        return null
    }

    fun getBookById(bookId: Int): HadithBook? {
        val db = getDb() ?: return null
        try {
            val cursor = db.rawQuery("SELECT id, title_ar, title_en, author_ar, author_en, length FROM $TABLE_BOOKS WHERE id = ? LIMIT 1", arrayOf(bookId.toString()))
            cursor.use {
                if (it.moveToNext()) {
                    return HadithBook(
                        id = it.getInt(0),
                        titleAr = it.getString(1) ?: "",
                        titleEn = it.getString(2) ?: "",
                        authorAr = it.getString(3) ?: "",
                        authorEn = it.getString(4) ?: "",
                        length = it.getInt(5)
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting book by id: ${e.message}", e)
        }
        return null
    }

    fun getFavoriteHadiths(): List<HadithItem> {
        val list = mutableListOf<HadithItem>()
        val db = getDb() ?: return list

        try {
            val cursor = db.rawQuery("SELECT * FROM $TABLE_HADITHS WHERE is_favorite = 1 ORDER BY id DESC", null)
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToHadithItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching favorite hadiths: ${e.message}", e)
        }
        return list
    }

    fun setFavorite(id: Int, isFavorite: Boolean): Boolean {
        val db = getDb() ?: return false
        return try {
            val values = ContentValues().apply {
                put("is_favorite", if (isFavorite) 1 else 0)
            }
            val rows = db.update(TABLE_HADITHS, values, "id = ?", arrayOf(id.toString()))
            rows > 0
        } catch (e: Exception) {
            Log.e(TAG, "Error updating favorite for hadith $id: ${e.message}", e)
            false
        }
    }

    fun getTotalHadithCount(): Int {
        val db = getDb() ?: return 0
        return try {
            val cursor = db.rawQuery("SELECT COUNT(*) FROM $TABLE_HADITHS", null)
            cursor.use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
        } catch (e: Exception) {
            0
        }
    }

    private fun cursorToHadithItem(cursor: Cursor): HadithItem {
        return HadithItem(
            id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
            bookId = cursor.getInt(cursor.getColumnIndexOrThrow("book_id")),
            bookName = cursor.getString(cursor.getColumnIndexOrThrow("book_name")) ?: "",
            bookAuthor = cursor.getString(cursor.getColumnIndexOrThrow("book_author")) ?: "",
            chapterId = cursor.getInt(cursor.getColumnIndexOrThrow("chapter_id")),
            chapterName = cursor.getString(cursor.getColumnIndexOrThrow("chapter_name")) ?: "",
            hadithNumber = cursor.getInt(cursor.getColumnIndexOrThrow("hadith_number")),
            arabicText = cursor.getString(cursor.getColumnIndexOrThrow("arabic_text")) ?: "",
            arabicClean = cursor.getString(cursor.getColumnIndexOrThrow("arabic_clean")) ?: "",
            englishNarrator = cursor.getString(cursor.getColumnIndexOrThrow("english_narrator")) ?: "",
            englishText = cursor.getString(cursor.getColumnIndexOrThrow("english_text")) ?: "",
            referenceText = cursor.getString(cursor.getColumnIndexOrThrow("reference_text")) ?: "",
            isFavorite = cursor.getInt(cursor.getColumnIndexOrThrow("is_favorite")) == 1
        )
    }
}
