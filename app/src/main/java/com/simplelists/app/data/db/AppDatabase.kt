package com.simplelists.app.data.db

import android.content.Context
import android.net.Uri
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class DefaultListType(
    val name: String,
    val description: String,
    val searchUrl: String
)

private val DEFAULT_LIST_TYPES = listOf(
    DefaultListType("Música", "Buscar en Spotify", "https://open.spotify.com/search/{query}"),
    DefaultListType("General", "Buscar en Google", "https://www.google.com/search?q={query}"),
    DefaultListType("Youtuber", "Buscar en YouTube", "https://www.youtube.com/results?search_query={query}"),
    DefaultListType("Libro", "Buscar en Goodreads", "https://www.goodreads.com/search?q={query}"),
    DefaultListType("Película", "Buscar en IMDb", "https://www.imdb.com/find/?q={query}"),
    DefaultListType("Serie", "Buscar en IMDb", "https://www.imdb.com/find/?q={query}"),
    DefaultListType("Anime", "Buscar en Anime Planet", "https://www.anime-planet.com/anime/all?name={query}"),
    DefaultListType("Manga", "Buscar en Anime Planet", "https://www.anime-planet.com/manga/all?name={query}"),
    DefaultListType("Actor/actress", "Buscar en IMDb", "https://www.imdb.com/find/?q={query}"),
    DefaultListType("Knowledge", "Buscar en Wikipedia", "https://es.wikipedia.org/w/index.php?search={query}"),
    DefaultListType("Compra", "Buscar en Mercado Libre", "https://www.mercadolibre.com.ar/jm/search?as_word={query}")
)

private val LEGACY_TYPE_NAMES = mapOf(
    "Music" to "Música",
    "General" to "General",
    "Youtuber" to "Youtuber",
    "Book" to "Libro",
    "Movie" to "Película",
    "Series" to "Serie",
    "Anime" to "Anime",
    "Manga" to "Manga",
    "Actor" to "Actor/actress",
    "Knowledge" to "Knowledge",
    "Shopping" to "Compra"
)

private fun sqlString(value: String): String = value.replace("'", "''")

private fun seedDefaultTypes(db: SupportSQLiteDatabase) {
    val count = db.query("SELECT COUNT(*) FROM list_types").use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }
    if (count == 0) {
        DEFAULT_LIST_TYPES.forEach { type ->
            db.execSQL(
                "INSERT OR IGNORE INTO list_types (name, description, searchUrl) VALUES (" +
                    "'${sqlString(type.name)}', " +
                    "'${sqlString(type.description)}', " +
                    "'${sqlString(type.searchUrl)}')"
            )
        }
    }
}

@Database(
    entities = [
        TabEntity::class,
        ItemEntity::class,
        TagEntity::class,
        ItemTagCrossRef::class,
        ListTypeEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tabDao(): TabDao
    abstract fun itemDao(): ItemDao
    abstract fun tagDao(): TagDao
    abstract fun listTypeDao(): ListTypeDao

    companion object {
        const val DB_NAME = "simplelists.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tabs ADD COLUMN type TEXT")
                db.execSQL("ALTER TABLE items ADD COLUMN done INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS list_types (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "description TEXT NOT NULL, " +
                        "searchUrl TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_list_types_name " +
                        "ON list_types (name)"
                )
                db.execSQL("ALTER TABLE tabs ADD COLUMN isPrivate INTEGER NOT NULL DEFAULT 0")
                LEGACY_TYPE_NAMES.forEach { (legacy, current) ->
                    db.execSQL(
                        "UPDATE tabs SET type = '${sqlString(current)}' " +
                            "WHERE type = '${sqlString(legacy)}'"
                    )
                }
                seedDefaultTypes(db)
            }
        }
    }
}

object DbProvider {

    @Volatile
    private var instance: AppDatabase? = null

    fun get(context: Context): AppDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                AppDatabase.DB_NAME
            )
                .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        seedDefaultTypes(db)
                    }

                    override fun onOpen(db: SupportSQLiteDatabase) {
                        seedDefaultTypes(db)
                    }
                })
                .build()
                .also { instance = it }
        }

    fun close() {
        synchronized(this) {
            instance?.close()
            instance = null
        }
    }

    suspend fun export(context: Context, target: Uri): Boolean = withContext(Dispatchers.IO) {
        val db = get(context)
        // Volcar el WAL al archivo principal para que la copia esté completa
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }

        val dbFile = context.getDatabasePath(AppDatabase.DB_NAME)
        try {
            context.contentResolver.openOutputStream(target)?.use { out ->
                dbFile.inputStream().use { it.copyTo(out) }
            } ?: return@withContext false
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun import(context: Context, source: Uri): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath(AppDatabase.DB_NAME)
        val walFile = java.io.File(dbFile.parentFile, AppDatabase.DB_NAME + "-wal")
        val shmFile = java.io.File(dbFile.parentFile, AppDatabase.DB_NAME + "-shm")

        // Validar que sea una base SQLite antes de pisar la actual
        val header = CharArray(16)
        try {
            appContext.contentResolver.openInputStream(source)?.use { input ->
                val bytes = ByteArray(16)
                if (input.read(bytes) != 16) return@withContext false
                for (i in 0 until 16) header[i] = bytes[i].toInt().toChar()
            } ?: return@withContext false
        } catch (e: Exception) {
            return@withContext false
        }
        if (!String(header).contentEquals("SQLite format 3\u0000")) return@withContext false

        close()
        try {
            walFile.delete()
            shmFile.delete()
            appContext.contentResolver.openInputStream(source)?.use { input ->
                dbFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext false
            get(appContext)
            true
        } catch (e: Exception) {
            false
        }
    }
}
