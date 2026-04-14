package com.example.namecardocr.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.namecardocr.data.dao.BusinessCardImageDao
import com.example.namecardocr.data.dao.ContactDao
import com.example.namecardocr.data.dao.ContactProjectDao
import com.example.namecardocr.data.dao.ProjectDao
import com.example.namecardocr.data.entity.BusinessCardImage
import com.example.namecardocr.data.entity.Contact
import com.example.namecardocr.data.entity.ContactProjectCrossRef
import com.example.namecardocr.data.entity.Project

@Database(
    entities = [
        Contact::class,
        Project::class,
        ContactProjectCrossRef::class,
        BusinessCardImage::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun contactDao(): ContactDao
    abstract fun projectDao(): ProjectDao
    abstract fun contactProjectDao(): ContactProjectDao
    abstract fun businessCardImageDao(): BusinessCardImageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "namecard_db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()

                INSTANCE = instance
                instance
            }
        }
    }
}