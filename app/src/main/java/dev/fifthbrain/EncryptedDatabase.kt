package dev.fifthbrain

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

private const val alias = "study-db-key"

private fun passphrase(context: Context): ByteArray {
    val prefs = context.getSharedPreferences(alias, Context.MODE_PRIVATE)
    val wrapped = prefs.getString("wrapped", null)
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val key =
        store.getKey(alias, null) as SecretKey?
            ?: run {
                check(wrapped == null)
                KeyGenerator.getInstance("AES", "AndroidKeyStore")
                    .apply {
                        init(
                            KeyGenParameterSpec.Builder(
                                    alias,
                                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                                )
                                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                                .build()
                        )
                    }
                    .generateKey()
            }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    if (wrapped != null) {
        val bytes = Base64.decode(wrapped, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        return cipher.doFinal(bytes, 12, bytes.size - 12)
    }
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val secret = Base64.encode(SecureRandom().generateSeed(32), Base64.NO_WRAP)
    val encoded = Base64.encodeToString(cipher.iv + cipher.doFinal(secret), Base64.NO_WRAP)
    check(prefs.edit().putString("wrapped", encoded).commit())
    return secret
}

@Synchronized
internal fun encryptedDatabase(context: Context, name: String = "study.db"): StudyDatabase {
    System.loadLibrary("sqlcipher")
    val key = passphrase(context)
    val file = context.getDatabasePath(name)
    if (
        file.exists() &&
            file.inputStream().use {
                ByteArray(16)
                    .also { header -> it.read(header) }
                    .contentEquals("SQLite format 3\u0000".toByteArray())
            }
    ) {
        migrate(file, key)
    }
    return StudyDatabase.builder(context, name)
        .openHelperFactory(SupportOpenHelperFactory(key))
        .build()
}

private fun migrate(file: File, key: ByteArray) {
    val temp = File(file.path + ".encrypted")
    android.database.sqlite.SQLiteDatabase.deleteDatabase(temp)
    // ATTACH inherits the source connection’s no-create flag.
    check(temp.createNewFile())
    SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        db.rawQuery("PRAGMA journal_mode=DELETE", null).use {
            check(it.moveToFirst() && it.getString(0) == "delete")
        }
        db.execSQL(
            "ATTACH DATABASE ? AS encrypted KEY ?",
            arrayOf(temp.path, String(key, Charsets.US_ASCII)),
        )
        db.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { check(it.moveToFirst()) }
        db.execSQL("PRAGMA encrypted.user_version = ${db.version}")
        db.execSQL("DETACH DATABASE encrypted")
    }
    // Replace the original only after a complete export and a successful keyed read.
    SQLiteDatabase.openDatabase(temp.path, key, null, SQLiteDatabase.OPEN_READONLY, null).use {
        check(it.version > 0)
    }
    android.system.Os.rename(temp.path, file.path)
}

suspend fun StudyDatabase.signOut() =
    withContext(NonCancellable + Dispatchers.IO) { clearAllTables() }
