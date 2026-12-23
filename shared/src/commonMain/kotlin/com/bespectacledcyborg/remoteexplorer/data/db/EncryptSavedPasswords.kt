package com.bespectacledcyborg.remoteexplorer.data.db

import androidx.sqlite.SQLiteConnection
import androidx.room.migration.Migration
import com.bespectacledcyborg.remoteexplorer.data.crypto.CredentialCipher
import com.bespectacledcyborg.remoteexplorer.data.crypto.SecretText
import com.bespectacledcyborg.remoteexplorer.data.crypto.isEncrypted

/**
 * Re-encrypts the passwords already saved on a device. Hand-written rather than an
 * `AutoMigration` because the schema does not change at all — the column stays TEXT, and it is
 * the *contents* that move from plaintext to ciphertext. Room has no way to express that.
 *
 * The version bump to 9 exists purely to give this a hook to run in.
 *
 * Idempotent by construction: a row that already carries the encrypted prefix is left alone, so
 * a partially applied migration (killed mid-upgrade) re-runs without double-encrypting and
 * locking the user out of their own share.
 */
class EncryptSavedPasswords(private val cipher: CredentialCipher) : Migration(8, 9) {

    override fun migrate(connection: SQLiteConnection) {
        val updates = connection.prepare("SELECT id, password FROM Connection").use { row ->
            buildList {
                while (row.step()) {
                    if (row.isNull(1)) continue
                    val stored = row.getText(1)
                    if (!isEncrypted(stored)) add(row.getInt(0) to cipher.encrypt(SecretText(stored)))
                }
            }
        }
        updates.forEach { (id, encrypted) ->
            connection.prepare("UPDATE Connection SET password = ? WHERE id = ?").use { update ->
                update.bindText(1, encrypted)
                update.bindInt(2, id)
                update.step()
            }
        }
    }
}
