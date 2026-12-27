package com.percin.ultimategym.util

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

lateinit var appContext: Context

actual fun sendFeedbackMail(body: String): Boolean {
    return try {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data    = "mailto:".toUri()
            putExtra(Intent.EXTRA_EMAIL,   arrayOf(FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, "UltimateGYM Feedback")
            putExtra(Intent.EXTRA_TEXT,    body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        true
    } catch (e: Exception) { false }
}