package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.AcademicHierarchyDao
import com.example.data.local.entity.*

@Database(
    entities = [
        AcademicYearEntity::class,
        SemesterEntity::class,
        SubjectEntity::class,
        StudyMaterialEntity::class,
        MeetingEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class ClassroomDatabase : RoomDatabase() {

    abstract fun academicHierarchyDao(): AcademicHierarchyDao

    companion object {
        @Volatile
        private var INSTANCE: ClassroomDatabase? = null

        fun getInstance(context: Context): ClassroomDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ClassroomDatabase::class.java,
                    "classroom_hierarchy.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
