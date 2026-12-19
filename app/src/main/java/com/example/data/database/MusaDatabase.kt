package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SongEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        QueueItemEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class MusaDatabase : RoomDatabase() {
    abstract fun musaDao(): MusaDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN isAvailable INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN inLibrary INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS radio_stations (
                        id TEXT NOT NULL PRIMARY KEY,
                        kind TEXT NOT NULL,
                        name TEXT NOT NULL,
                        subtitle TEXT NOT NULL DEFAULT '',
                        streamUrl TEXT,
                        frequencyKhz INTEGER NOT NULL DEFAULT 0,
                        artworkUrl TEXT,
                        formatLabel TEXT NOT NULL DEFAULT '',
                        isFavorite INTEGER NOT NULL DEFAULT 0,
                        playCount INTEGER NOT NULL DEFAULT 0,
                        lastPlayedAt INTEGER NOT NULL DEFAULT 0,
                        dateAdded INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS radio_stations_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        subtitle TEXT NOT NULL DEFAULT '',
                        streamUrl TEXT NOT NULL DEFAULT '',
                        country TEXT NOT NULL DEFAULT '',
                        city TEXT NOT NULL DEFAULT '',
                        genre TEXT NOT NULL DEFAULT '',
                        language TEXT NOT NULL DEFAULT '',
                        category TEXT NOT NULL DEFAULT '',
                        artworkUrl TEXT,
                        formatLabel TEXT NOT NULL DEFAULT '',
                        isFavorite INTEGER NOT NULL DEFAULT 0,
                        isCustom INTEGER NOT NULL DEFAULT 0,
                        playCount INTEGER NOT NULL DEFAULT 0,
                        lastPlayedAt INTEGER NOT NULL DEFAULT 0,
                        dateAdded INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE IF EXISTS radio_stations")
                db.execSQL("ALTER TABLE radio_stations_new RENAME TO radio_stations")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Recrear tabla songs solo con columnas locales, índices y metadatos incrementales
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS songs_local (
                        id TEXT NOT NULL PRIMARY KEY,
                        uri TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        durationMs INTEGER NOT NULL,
                        artworkUri TEXT,
                        localPath TEXT,
                        folderName TEXT NOT NULL DEFAULT 'Almacenamiento local',
                        isFavorite INTEGER NOT NULL DEFAULT 0,
                        playCount INTEGER NOT NULL DEFAULT 0,
                        lastPlayedAt INTEGER NOT NULL DEFAULT 0,
                        dateAdded INTEGER NOT NULL DEFAULT 0,
                        lastModified INTEGER NOT NULL DEFAULT 0,
                        fileSizeBytes INTEGER NOT NULL DEFAULT 0,
                        bitrateKbps INTEGER NOT NULL DEFAULT 0,
                        sampleRateHz INTEGER NOT NULL DEFAULT 0,
                        mimeType TEXT NOT NULL DEFAULT 'audio/mpeg',
                        isAvailable INTEGER NOT NULL DEFAULT 1,
                        inLibrary INTEGER NOT NULL DEFAULT 1
                    )
                    """.trimIndent()
                )

                // Conservar archivos locales y archivos previamente descargados en disco local
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO songs_local (
                        id, uri, title, artist, album, durationMs, artworkUri, localPath,
                        folderName, isFavorite, playCount, lastPlayedAt, dateAdded, lastModified,
                        fileSizeBytes, bitrateKbps, sampleRateHz, mimeType, isAvailable, inLibrary
                    )
                    SELECT
                        id,
                        CASE
                            WHEN sourceType = 'DOWNLOADED' AND localPath IS NOT NULL AND TRIM(localPath) != ''
                            THEN localPath
                            ELSE uri
                        END,
                        title, artist, album, durationMs, artworkUri, localPath,
                        'Almacenamiento local',
                        isFavorite, playCount, lastPlayedAt, dateAdded, 0,
                        fileSizeBytes, bitrateKbps, sampleRateHz, mimeType, isAvailable, inLibrary
                    FROM songs
                    WHERE sourceType = 'LOCAL'
                       OR (sourceType = 'DOWNLOADED' AND localPath IS NOT NULL AND TRIM(localPath) != '')
                    """.trimIndent()
                )

                // Limpiar referencias huérfanas de pistas online/radio en playlists y cola
                db.execSQL("DELETE FROM playlist_songs WHERE songId NOT IN (SELECT id FROM songs_local)")
                db.execSQL("DELETE FROM playback_queue WHERE songId NOT IN (SELECT id FROM songs_local)")

                db.execSQL("DROP TABLE songs")
                db.execSQL("ALTER TABLE songs_local RENAME TO songs")

                // Crear índices para consultas rápidas y ordenamiento instantáneo
                db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_isAvailable_inLibrary ON songs (isAvailable, inLibrary)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_artist ON songs (artist)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_album ON songs (album)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_folderName ON songs (folderName)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_isFavorite ON songs (isFavorite)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_dateAdded ON songs (dateAdded)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_lastPlayedAt ON songs (lastPlayedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_songs_playCount ON songs (playCount)")

                // 2. Eliminar tablas online obsoletas
                db.execSQL("DROP TABLE IF EXISTS radio_stations")
                db.execSQL("DROP TABLE IF EXISTS downloads")
            }
        }

        @Volatile
        private var INSTANCE: MusaDatabase? = null

        fun getInstance(context: Context): MusaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MusaDatabase::class.java,
                    "musa_music.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
