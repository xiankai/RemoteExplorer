package com.bespectacledcyborg.remoteexplorer.data.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.bespectacledcyborg.remoteexplorer.data.crypto.CredentialCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

fun openAppDatabase(credentialCipher: CredentialCipher): AppDatabase {
    val directory = checkNotNull(
        NSFileManager.defaultManager.URLForDirectory(
            NSApplicationSupportDirectory, NSUserDomainMask, null, create = true, error = null,
        )?.path
    ) { "No Application Support directory" }
    return Room.databaseBuilder<AppDatabase>("$directory/remote-explorer.db")
        .addTypeConverter(CredentialConverters(credentialCipher))
        .addMigrations(EncryptSavedPasswords(credentialCipher), RetireOldestFirst)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
