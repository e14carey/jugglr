package com.jugglr.app.mail

import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Reads llmr's suggestions. If llmr isn't installed or Jugglr doesn't hold its permission (for
 * example llmr signed with another key), everything returns empty and the feature stays hidden.
 */
class MailSuggestions(context: Context) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver

    /** Pending suggestions, re-read whenever llmr reports a change. */
    fun observe(): Flow<List<Suggestion>> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(read())
            }
        }
        // Android 17 refuses to observe an authority no installed app provides: without llmr, the
        // strip stays hidden (until the next app start after llmr is installed).
        val observing = try {
            resolver.registerContentObserver(MailContract.PENDING_URI, true, observer)
            true
        } catch (_: SecurityException) {
            false
        }
        trySend(if (observing) read() else emptyList())
        awaitClose { if (observing) resolver.unregisterContentObserver(observer) }
    }.flowOn(Dispatchers.IO)

    suspend fun accept(messageId: String): Boolean = mark(MailContract.METHOD_ACCEPT, messageId)

    suspend fun dismiss(messageId: String): Boolean = mark(MailContract.METHOD_DISMISS, messageId)

    private suspend fun mark(method: String, messageId: String): Boolean = withContext(Dispatchers.IO) {
        if (!available()) return@withContext false
        try {
            resolver.call(MailContract.AUTHORITY_URI, method, messageId, null)?.getBoolean(MailContract.RESULT_OK) == true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false // llmr not installed
        }
    }

    private fun available(): Boolean =
        app.checkSelfPermission(MailContract.PERMISSION) == PackageManager.PERMISSION_GRANTED

    private fun read(): List<Suggestion> {
        if (!available()) return emptyList()
        return try {
            resolver.query(MailContract.PENDING_URI, null, null, null, null)?.use(::rows).orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }

    private fun rows(c: Cursor): List<Suggestion> {
        fun col(name: String) = c.getColumnIndex(name)
        val id = col(MailContract.Columns.MESSAGE_ID)
        val thread = col(MailContract.Columns.THREAD_ID)
        val name = col(MailContract.Columns.FROM_NAME)
        val addr = col(MailContract.Columns.FROM_ADDR)
        val subject = col(MailContract.Columns.SUBJECT)
        val received = col(MailContract.Columns.RECEIVED_AT)
        val category = col(MailContract.Columns.CATEGORY)
        val priority = col(MailContract.Columns.PRIORITY)
        val summary = col(MailContract.Columns.SUMMARY)
        val action = col(MailContract.Columns.ACTION)
        val due = col(MailContract.Columns.DUE)
        if (id < 0 || summary < 0) return emptyList() // An llmr whose contract doesn't match.
        fun str(i: Int) = if (i < 0 || c.isNull(i)) null else c.getString(i)
        val out = ArrayList<Suggestion>(c.count)
        while (c.moveToNext()) {
            out += Suggestion(
                messageId = c.getString(id),
                threadId = str(thread).orEmpty(),
                fromName = str(name).orEmpty(),
                fromAddr = str(addr).orEmpty(),
                subject = str(subject).orEmpty(),
                receivedAt = if (received < 0 || c.isNull(received)) 0 else c.getLong(received),
                category = str(category),
                priority = if (priority < 0 || c.isNull(priority)) null else c.getInt(priority),
                summary = str(summary).orEmpty(),
                action = str(action),
                due = str(due),
            )
        }
        return out
    }
}
