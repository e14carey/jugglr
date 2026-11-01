package com.jugglr.app.mail

import android.net.Uri

/**
 * Jugglr's copy of llmr's SummaryContract (llmr: app/src/main/java/com/llmr/app/provider/SummaryContract.kt).
 * Change both together.
 *
 * llmr reads Gmail on the phone and summarises important mail with an on-device model; Jugglr only
 * reads those summaries through this provider and has no network access. The permission is
 * signature level: it is granted only because llmr and Jugglr are signed with the same key.
 */
object MailContract {
    const val LLMR_PACKAGE = "com.llmr.app"
    const val AUTHORITY = "com.llmr.app.summaries"
    const val PERMISSION = "com.llmr.permission.READ_SUMMARIES"
    const val ACTION_NEW_SUMMARIES = "com.llmr.action.NEW_SUMMARIES"
    const val EXTRA_COUNT = "count"

    val AUTHORITY_URI: Uri = Uri.parse("content://$AUTHORITY")
    val PENDING_URI: Uri = Uri.parse("content://$AUTHORITY/pending")

    const val METHOD_ACCEPT = "accept"
    const val METHOD_DISMISS = "dismiss"
    const val RESULT_OK = "ok"

    object Columns {
        const val MESSAGE_ID = "message_id"
        const val THREAD_ID = "thread_id"
        const val FROM_NAME = "from_name"
        const val FROM_ADDR = "from_addr"
        const val SUBJECT = "subject"
        const val RECEIVED_AT = "received_at"
        const val CATEGORY = "category"
        const val PRIORITY = "priority"
        const val SUMMARY = "summary"
        const val ACTION = "action"
        const val DUE = "due"
    }
}
