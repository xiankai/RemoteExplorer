package com.bespectacledcyborg.remoteexplorer.data.db

import androidx.sqlite.execSQL
import androidx.sqlite.SQLiteConnection
import androidx.room.migration.Migration
import com.bespectacledcyborg.remoteexplorer.data.newestAdditionsPath

object RetireOldestFirst : Migration(24, 25) {
    override fun migrate(connection: SQLiteConnection) {
        connection.prepare(
            "UPDATE FolderSort SET sort = 'ADDED_DESC' " +  // stack-reviewer-ignore: intended; on the newest-additions view both old time sorts ordered by the index's added date (asFolder put it in lastModified), so either one maps to the created sort, and no oldest-created sort exists
                "WHERE path = ? AND sort IN ('LAST_MODIFIED_ASC', 'LAST_MODIFIED_DESC')"
        ).use {
            it.bindText(1, newestAdditionsPath)
            it.step()
        }
        connection.execSQL("UPDATE FolderSort SET sort = 'LAST_MODIFIED_DESC' WHERE sort = 'LAST_MODIFIED_ASC'")
        connection.execSQL("UPDATE settings SET defaultSort = 'LAST_MODIFIED_DESC' WHERE defaultSort = 'LAST_MODIFIED_ASC'")
    }
}
