package com.bespectacledcyborg.remoteexplorer.data.db

import android.content.Context
import androidx.room.Room
import com.bespectacledcyborg.remoteexplorer.data.crypto.KeystoreCredentialCipher

fun openAppDatabase(context: Context): AppDatabase {
    val credentialCipher = KeystoreCredentialCipher()
    return Room.databaseBuilder(context, AppDatabase::class.java, "remote-explorer")
        .addTypeConverter(CredentialConverters(credentialCipher))
        .addMigrations(EncryptSavedPasswords(credentialCipher), RetireOldestFirst)
        .build()
}
