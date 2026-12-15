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
    version = 3,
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
                // Migrate previously leaked RADIO_LIVE entries into dedicated radio_stations table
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
                // Remove unreferenced RADIO_LIVE rows from songs and hide any referenced ones from libraries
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

        @Volatile
        private var INSTANCE: MusaDatabase? = null

        fun getInstance(context: Context): MusaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MusaDatabase::class.java,
                    "musa_music.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
