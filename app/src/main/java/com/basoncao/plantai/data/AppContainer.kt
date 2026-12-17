package com.basoncao.plantai.data

import android.content.Context
import androidx.room.Room

/** Manual dependency container; keeps the app free of a DI framework. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: PlantDatabase by lazy {
        Room.databaseBuilder(appContext, PlantDatabase::class.java, "plantai.db")
            .fallbackToDestructiveMigration()
            .build()
    }

    val repository: PlantRepository by lazy { PlantRepository(database) }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
}
