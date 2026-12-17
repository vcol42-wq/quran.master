package com.sabah.bikhushue

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

class FortiesDatabaseHelper(private val context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val TAG = "FortiesDbHelper"
        private const val DATABASE_NAME = "hadiths.db"
        private const val DATABASE_VERSION = 1

        const val TABLE_HADITH = "hadiths"
        const val TABLE_HADITH_FTS = "hadiths_fts"
        const val TABLE_BOOKS = "books"
        const val TABLE_CHAPTERS = "chapters"

        const val BOOK_NAWAWI = 10
        const val BOOK_QUDSI = 11
        const val BOOK_SHAH = 12

        const val COL_ID = "id"
        const val COL_BOOK_ID = "book_id"
        const val COL_BOOK_TITLE = "book_name"
        const val COL_BOOK_AUTHOR = "book_author"
        const val COL_HADITH_NUMBER = "hadith_number"
        const val COL_ARABIC_TEXT = "arabic_text"
        const val COL_ENGLISH_NARRATOR = "english_narrator"
        const val COL_ENGLISH_TEXT = "english_text"
        const val COL_CHAPTER_NAME = "chapter_name"
        const val COL_REFERENCE_TEXT = "reference_text"
        const val COL_IS_FAVORITE = "is_favorite"
    }

    override fun onCreate(db: SQLiteDatabase) {
        // Pre-built unified database downloaded from cloud
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Upgrades handled via cloud
    }

    fun isDatabaseReady(): Boolean {
        return HadithDatabaseHelper(context).isDatabaseReady()
    }

    /**
     * جلب قائمة الـ 17 كتاباً في مكتبة الأحاديث النبوية مع دمج الإحصائيات الفعلية من قاعدة البيانات
     */
    fun getAllLibraryBooks(): List<HadithBook> {
        val defaultCatalog = HadithBook.getDefaultCatalog()
        if (!isDatabaseReady()) return defaultCatalog

        val dbCounts = mutableMapOf<Int, Int>()
        try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                "SELECT id, length FROM $TABLE_BOOKS",
                null
            )
            cursor.use {
                while (it.moveToNext()) {
                    dbCounts[it.getInt(0)] = it.getInt(1)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Fallback to catalog counts: ${e.message}")
        }

        return defaultCatalog.map { book ->
            val actualCount = dbCounts[book.id]
            if (actualCount != null && actualCount > 0) {
                book.copy(length = actualCount)
            } else {
                book
            }
        }
    }

    /**
     * جلب عدد الأحاديث الفعلي لكتاب معين (أو باب محدد داخل الكتاب)
     */
    fun getBookHadithCount(bookId: Int, chapterName: String? = null): Int {
        if (!isDatabaseReady()) {
            return HadithBook.getCatalogBookById(bookId)?.length ?: 0
        }
        try {
            val db = readableDatabase
            val sql = if (!chapterName.isNullOrBlank()) {
                "SELECT COUNT(*) FROM $TABLE_HADITH WHERE $COL_BOOK_ID = ? AND $COL_CHAPTER_NAME = ?"
            } else {
                "SELECT COUNT(*) FROM $TABLE_HADITH WHERE $COL_BOOK_ID = ?"
            }
            val args = if (!chapterName.isNullOrBlank()) {
                arrayOf(bookId.toString(), chapterName)
            } else {
                arrayOf(bookId.toString())
            }
            val cursor = db.rawQuery(sql, args)
            cursor.use {
                if (it.moveToFirst()) return it.getInt(0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error counting hadiths for book $bookId: ${e.message}", e)
        }
        return HadithBook.getCatalogBookById(bookId)?.length ?: 0
    }

    /**
     * جلب أحاديث أي كتاب من الكتب الـ 17 مع دعم التصفح المجزأ (Windowed Pagination) للكتب الضخمة
     * ودعم الفلترة حسب الباب (chapterName).
     */
    fun getHadithsForBook(
        bookId: Int,
        chapterName: String? = null,
        limit: Int = 300,
        offset: Int = 0
    ): List<FortiesHadithItem> {
        val list = mutableListOf<FortiesHadithItem>()
        if (!isDatabaseReady()) return list

        try {
            val db = readableDatabase
            val sql = if (!chapterName.isNullOrBlank()) {
                """
                SELECT * FROM $TABLE_HADITH
                WHERE $COL_BOOK_ID = ? AND $COL_CHAPTER_NAME = ?
                ORDER BY $COL_HADITH_NUMBER ASC, $COL_ID ASC
                LIMIT ? OFFSET ?
                """.trimIndent()
            } else {
                """
                SELECT * FROM $TABLE_HADITH
                WHERE $COL_BOOK_ID = ?
                ORDER BY $COL_HADITH_NUMBER ASC, $COL_ID ASC
                LIMIT ? OFFSET ?
                """.trimIndent()
            }

            val args = if (!chapterName.isNullOrBlank()) {
                arrayOf(bookId.toString(), chapterName, limit.toString(), offset.toString())
            } else {
                arrayOf(bookId.toString(), limit.toString(), offset.toString())
            }

            val cursor = db.rawQuery(sql, args)
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching hadiths for book $bookId: ${e.message}", e)
        }
        return list
    }

    /**
     * جلب الأبواب الفقهية/الموضوعية الخاصة بكتاب معين مع عدد الأحاديث في كل باب وأول رقم حديث
     */
    fun getChaptersForBook(bookId: Int): List<HadithChapterInfo> {
        val chapters = mutableListOf<HadithChapterInfo>()
        if (!isDatabaseReady()) return chapters

        try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                """
                SELECT chapter_id, $COL_CHAPTER_NAME, COUNT(*), MIN($COL_HADITH_NUMBER)
                FROM $TABLE_HADITH
                WHERE $COL_BOOK_ID = ? AND $COL_CHAPTER_NAME IS NOT NULL AND TRIM($COL_CHAPTER_NAME) != ''
                GROUP BY $COL_CHAPTER_NAME
                ORDER BY MIN($COL_ID) ASC
                """.trimIndent(),
                arrayOf(bookId.toString())
            )
            cursor.use {
                while (it.moveToNext()) {
                    val chId = it.getInt(0)
                    val chName = it.getString(1)?.trim() ?: ""
                    val count = it.getInt(2)
                    val firstNum = it.getInt(3)
                    if (chName.isNotEmpty()) {
                        chapters.add(HadithChapterInfo(chId, chName, count, firstNum))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching chapters for book $bookId: ${e.message}", e)
        }
        return chapters
    }

    /**
     * معرفة الترتيب الفعلي (0-based index) لحديث معين داخل الكتاب للانتقال الفوري أو استئناف القراءة
     */
    fun getHadithIndexInBook(bookId: Int, hadithNumber: Int): Int {
        if (!isDatabaseReady() || hadithNumber <= 1) return 0
        try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_HADITH WHERE $COL_BOOK_ID = ? AND $COL_HADITH_NUMBER < ?",
                arrayOf(bookId.toString(), hadithNumber.toString())
            )
            cursor.use {
                if (it.moveToFirst()) return it.getInt(0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error finding hadith index: ${e.message}", e)
        }
        return 0
    }

    /**
     * البحث في كتاب محدد أو في جميع كتب المكتبة الـ 17
     */
    fun searchInLibrary(query: String, bookId: Int? = null, limit: Int = 150): List<FortiesHadithItem> {
        val list = mutableListOf<FortiesHadithItem>()
        if (!isDatabaseReady()) return list

        val trimmed = query.trim()
        if (trimmed.isEmpty()) return list

        // Check if query is a pure Hadith number
        val numericQuery = trimmed.toIntOrNull()
        if (numericQuery != null && bookId != null && bookId > 0) {
            try {
                val db = readableDatabase
                val cursor = db.rawQuery(
                    "SELECT * FROM $TABLE_HADITH WHERE $COL_BOOK_ID = ? AND $COL_HADITH_NUMBER = ? LIMIT 20",
                    arrayOf(bookId.toString(), numericQuery.toString())
                )
                cursor.use {
                    while (it.moveToNext()) {
                        list.add(cursorToItem(it))
                    }
                }
                if (list.isNotEmpty()) return list
            } catch (_: Exception) {}
        }

        val cleanQuery = HadithDatabaseHelper.normalizeArabic(trimmed)
        if (cleanQuery.isEmpty()) return list

        try {
            val db = readableDatabase
            var cursor: Cursor? = null

            // 1. Try fast FTS5 search first
            try {
                val tokens = cleanQuery.split("\\s+".toRegex()).filter { it.isNotBlank() }
                val ftsMatch = if (tokens.isNotEmpty()) tokens.joinToString(" ") { "$it*" } else "$cleanQuery*"
                val ftsSql = if (bookId != null && bookId > 0) {
                    "SELECT h.* FROM $TABLE_HADITH_FTS f JOIN $TABLE_HADITH h ON f.rowid = h.id WHERE $TABLE_HADITH_FTS MATCH ? AND h.$COL_BOOK_ID = ? LIMIT ?"
                } else {
                    "SELECT h.* FROM $TABLE_HADITH_FTS f JOIN $TABLE_HADITH h ON f.rowid = h.id WHERE $TABLE_HADITH_FTS MATCH ? LIMIT ?"
                }
                val ftsArgs = if (bookId != null && bookId > 0) {
                    arrayOf(ftsMatch, bookId.toString(), limit.toString())
                } else {
                    arrayOf(ftsMatch, limit.toString())
                }
                cursor = db.rawQuery(ftsSql, ftsArgs)
            } catch (eFts: Exception) {
                Log.w(TAG, "FTS search fallback: ${eFts.message}")
            }

            // 2. Fallback to LIKE search
            if (cursor == null || cursor.count == 0) {
                cursor?.close()
                val likeSql = if (bookId != null && bookId > 0) {
                    """
                    SELECT * FROM $TABLE_HADITH
                    WHERE $COL_BOOK_ID = ? AND (arabic_clean LIKE ? OR $COL_ARABIC_TEXT LIKE ? OR $COL_CHAPTER_NAME LIKE ?)
                    ORDER BY $COL_HADITH_NUMBER ASC
                    LIMIT ?
                    """.trimIndent()
                } else {
                    """
                    SELECT * FROM $TABLE_HADITH
                    WHERE (arabic_clean LIKE ? OR $COL_ARABIC_TEXT LIKE ? OR $COL_CHAPTER_NAME LIKE ?)
                    ORDER BY $COL_BOOK_ID ASC, $COL_HADITH_NUMBER ASC
                    LIMIT ?
                    """.trimIndent()
                }
                val pattern = "%$cleanQuery%"
                val rawPattern = "%$trimmed%"
                val likeArgs = if (bookId != null && bookId > 0) {
                    arrayOf(bookId.toString(), pattern, rawPattern, rawPattern, limit.toString())
                } else {
                    arrayOf(pattern, rawPattern, rawPattern, limit.toString())
                }
                cursor = db.rawQuery(likeSql, likeArgs)
            }

            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error searching library: ${e.message}", e)
        }
        return list
    }

    /**
     * جلب جميع الأحاديث المفضلة من كافة الكتب الـ 17 في المكتبة
     */
    fun getAllFavoriteHadiths(): List<FortiesHadithItem> {
        val list = mutableListOf<FortiesHadithItem>()
        if (!isDatabaseReady()) return list

        try {
            val db = readableDatabase
            val cursor = db.query(
                TABLE_HADITH,
                null,
                "$COL_IS_FAVORITE = 1",
                null,
                null,
                null,
                "$COL_BOOK_ID ASC, $COL_HADITH_NUMBER ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching all favorite hadiths: ${e.message}", e)
        }
        return list
    }

    fun getAllFavoritesCount(): Int {
        if (!isDatabaseReady()) return 0
        try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                "SELECT COUNT(*) FROM $TABLE_HADITH WHERE $COL_IS_FAVORITE = 1",
                null
            )
            cursor.use {
                if (it.moveToFirst()) return it.getInt(0)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting all favorites count: ${e.message}", e)
        }
        return 0
    }

    fun getAllFortiesHadiths(): List<FortiesHadithItem> {
        val list = mutableListOf<FortiesHadithItem>()
        if (!isDatabaseReady()) return list

        try {
            val db = readableDatabase
            val cursor = db.query(
                TABLE_HADITH,
                null,
                "$COL_BOOK_ID IN ($BOOK_NAWAWI, $BOOK_QUDSI, $BOOK_SHAH)",
                null,
                null,
                null,
                "$COL_BOOK_ID ASC, $COL_HADITH_NUMBER ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching all forties: ${e.message}", e)
        }
        return list
    }

    fun getHadithsByFortiesBook(bookId: Int): List<FortiesHadithItem> {
        val list = mutableListOf<FortiesHadithItem>()
        if (!isDatabaseReady()) return list

        val actualBookId = when (bookId) {
            1 -> BOOK_NAWAWI
            2 -> BOOK_QUDSI
            3 -> BOOK_SHAH
            else -> bookId
        }

        try {
            val db = readableDatabase
            val cursor = db.query(
                TABLE_HADITH,
                null,
                "$COL_BOOK_ID = ?",
                arrayOf(actualBookId.toString()),
                null,
                null,
                "$COL_HADITH_NUMBER ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToItem(it))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching forties by book: ${e.message}", e)
        }
        return list
    }

    fun getFavoriteFortiesHadiths(): List<FortiesHadithItem> {
        return getAllFavoriteHadiths()
    }

    fun getFavoriteHadiths(): List<FortiesHadithItem> {
        return getAllFavoriteHadiths()
    }

    fun searchForties(query: String, bookId: Int? = null): List<FortiesHadithItem> {
        return searchInLibrary(query, bookId)
    }

    fun setFavorite(hadithId: Int, isFavorite: Boolean): Boolean {
        if (!isDatabaseReady()) return false
        return try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_IS_FAVORITE, if (isFavorite) 1 else 0)
            }
            val rows = db.update(TABLE_HADITH, values, "$COL_ID = ?", arrayOf(hadithId.toString()))
            rows > 0
        } catch (e: Exception) {
            Log.e(TAG, "Error updating favorite: ${e.message}", e)
            false
        }
    }

    fun getCountsByFortiesBook(): Map<Int, Int> {
        val counts = mutableMapOf<Int, Int>()
        if (!isDatabaseReady()) return counts

        try {
            val db = readableDatabase
            val cursor = db.rawQuery(
                "SELECT $COL_BOOK_ID, COUNT(*) FROM $TABLE_HADITH GROUP BY $COL_BOOK_ID",
                null
            )
            cursor.use {
                while (it.moveToNext()) {
                    val bId = it.getInt(0)
                    counts[bId] = it.getInt(1)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting counts: ${e.message}", e)
        }
        return counts
    }

    fun getFortiesFavoritesCount(): Int {
        return getAllFavoritesCount()
    }

    private fun cursorToItem(cursor: Cursor): FortiesHadithItem {
        val refIdx = cursor.getColumnIndex("reference_text")
        val chIdx = cursor.getColumnIndex("chapter_name")
        val ref = if (refIdx != -1) cursor.getString(refIdx) ?: "" else ""
        val ch = if (chIdx != -1) cursor.getString(chIdx) ?: "" else ""

        val rawBookId = cursor.getInt(cursor.getColumnIndexOrThrow(COL_BOOK_ID))

        return FortiesHadithItem(
            id = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ID)),
            bookId = rawBookId,
            bookTitle = cursor.getString(cursor.getColumnIndexOrThrow(COL_BOOK_TITLE)) ?: "",
            bookAuthor = cursor.getString(cursor.getColumnIndexOrThrow(COL_BOOK_AUTHOR)) ?: "",
            hadithNumber = cursor.getInt(cursor.getColumnIndexOrThrow(COL_HADITH_NUMBER)),
            arabicText = cursor.getString(cursor.getColumnIndexOrThrow(COL_ARABIC_TEXT)) ?: "",
            englishNarrator = cursor.getString(cursor.getColumnIndexOrThrow(COL_ENGLISH_NARRATOR)) ?: "",
            englishText = cursor.getString(cursor.getColumnIndexOrThrow(COL_ENGLISH_TEXT)) ?: "",
            chapterName = ch,
            referenceText = ref,
            isFavorite = cursor.getInt(cursor.getColumnIndexOrThrow(COL_IS_FAVORITE)) == 1
        )
    }
}
