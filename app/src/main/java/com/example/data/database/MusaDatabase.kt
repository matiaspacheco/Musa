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
        RadioStationEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        QueueItemEntity::class,
        DownloadEntity::class
    ],
    version = 4,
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
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO radio_stations (
                        id, kind, name, subtitle, streamUrl, frequencyKhz, artworkUrl,
                        formatLabel, isFavorite, playCount, lastPlayedAt, dateAdded
                    )
                    SELECT
                        id, 'ONLINE', title, artist, COALESCE(remoteUrl, uri), 0, artworkUri,
                        mimeType, isFavorite, playCount, lastPlayedAt, dateAdded
                    FROM songs
                    WHERE sourceType = 'RADIO_LIVE'
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM songs
                    WHERE sourceType = 'RADIO_LIVE'
                      AND id NOT IN (SELECT DISTINCT songId FROM playlist_songs)
                    """.trimIndent()
                )
                db.execSQL("UPDATE songs SET inLibrary = 0 WHERE sourceType = 'RADIO_LIVE'")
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
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO radio_stations_new (
                        id, name, subtitle, streamUrl, artworkUrl, formatLabel,
                        isFavorite, isCustom, playCount, lastPlayedAt, dateAdded
                    )
                    SELECT
                        id,
                        name,
                        subtitle,
                        COALESCE(streamUrl, ''),
                        artworkUrl,
                        formatLabel,
                        isFavorite,
                        CASE WHEN id LIKE 'radio_custom_%' THEN 1 ELSE 0 END,
                        playCount,
                        lastPlayedAt,
                        dateAdded
                    FROM radio_stations
                    WHERE kind = 'ONLINE'
                      AND streamUrl IS NOT NULL
                      AND TRIM(streamUrl) != ''
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE radio_stations")
                db.execSQL("ALTER TABLE radio_stations_new RENAME TO radio_stations")
                db.execSQL(
                    """
                    DELETE FROM songs
                    WHERE sourceType NOT IN ('LOCAL', 'ARCHIVE_ORG', 'CUSTOM_STREAM', 'DOWNLOADED', 'RADIO_LIVE')
                      AND id NOT IN (SELECT DISTINCT songId FROM playlist_songs)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE songs
                    SET isAvailable = 0, inLibrary = 0
                    WHERE sourceType NOT IN ('LOCAL', 'ARCHIVE_ORG', 'CUSTOM_STREAM', 'DOWNLOADED', 'RADIO_LIVE')
                    """.trimIndent()
                )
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
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
