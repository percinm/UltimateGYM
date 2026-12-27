package com.percin.ultimategym.database

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

class AndroidDatabaseDriverFactory(private val context: Context) : DatabaseDriverFactory {
    // Tek bir driver paylasilir: bildirim receiver'i veritabanina yazinca
    // ekrandaki Flow'lar (History vb.) ayni driver uzerinden haberdar olur.
    override fun createDriver(): SqlDriver = shared ?: synchronized(lock) {
        shared ?: AndroidSqliteDriver(UGDatabase.Schema, context.applicationContext, "UGDatabase.db")
            .also { shared = it }
    }

    private companion object {
        private val lock = Any()
        @Volatile private var shared: SqlDriver? = null
    }
}
