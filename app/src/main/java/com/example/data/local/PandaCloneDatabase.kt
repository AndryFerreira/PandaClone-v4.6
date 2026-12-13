package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CloneInstanceEntity::class,
        CloneNotificationEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class PandaCloneDatabase : RoomDatabase() {

    abstract fun pandaCloneDao(): PandaCloneDao

    companion object {
        // Espacios PERSONAL/TRABAJO: las instancias existentes
        // quedan en el espacio 1 sin perder datos.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE clone_instances ADD COLUMN spaceId INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        // Badge personalizado (texto/emoji) sobre el icono.
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE clone_instances ADD COLUMN badgeText TEXT"
                )
            }
        }

        @Volatile
        private var INSTANCE: PandaCloneDatabase? = null

        fun getInstance(context: Context): PandaCloneDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PandaCloneDatabase::class.java,
                    "panda_clone_db",
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
