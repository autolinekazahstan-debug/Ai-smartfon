package com.autolinekazahstan.aismartfon

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Uses Android's standard share sheet / Telegram deep link.
 * It never reads private Telegram chats or sends messages silently.
 */
object TelegramBridge {
    fun shareText(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Поделиться через"))
    }

    fun openTelegram(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/"))
        context.startActivity(intent)
    }
}
