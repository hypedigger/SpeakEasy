package com.teacher.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConceptEntity::class,
        TranslationEntity::class,
        VerbEntity::class,
        ConjugationEntity::class,
        GrammarPageEntity::class,
        ProgressEntity::class,
        VerbProgressEntity::class,
        ReviewLogEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class TeacherDatabase : RoomDatabase() {

    abstract fun contentDao(): ContentDao
    abstract fun reviewDao(): ReviewDao
    abstract fun verbReviewDao(): VerbReviewDao

    companion object {
        @Volatile
        private var instance: TeacherDatabase? = null

        fun get(context: Context): TeacherDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                TeacherDatabase::class.java,
                "teacher.db",
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
                .also { instance = it }
        }
    }
}
