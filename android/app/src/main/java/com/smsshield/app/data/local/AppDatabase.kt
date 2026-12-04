package com.smsshield.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ScanRecordEntity::class, DeferredScanEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun scanRecordDao(): ScanRecordDao
    abstract fun deferredScanDao(): DeferredScanDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scan_records ADD COLUMN analysisSource TEXT NOT NULL DEFAULT 'LOCAL_OFFLINE'")
                db.execSQL("ALTER TABLE scan_records ADD COLUMN isVerifiedByCloud INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS deferred_scans (
                        scanId TEXT NOT NULL PRIMARY KEY,
                        contentHash TEXT NOT NULL,
                        encryptedRedactedPayload TEXT NOT NULL,
                        sourceType TEXT NOT NULL,
                        sourcePackage TEXT,
                        createdAtMs INTEGER NOT NULL,
                        expiresAtMs INTEGER NOT NULL,
                        retryCount INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "sms_shield.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
