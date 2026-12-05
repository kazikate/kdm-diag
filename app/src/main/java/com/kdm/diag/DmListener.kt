package com.kdm.diag

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DmListener : NotificationListenerService() {

    companion object {
        var lastAction: Notification.Action? = null
        var lastTitle: String? = null

        fun sendReply(context: Context, text: String): String {
            val a = lastAction
                ?: return "Kayıtlı yanıt eylemi yok. Önce bir DM al."
            val inputs = a.remoteInputs
            if (inputs == null || inputs.isEmpty()) return "Yanıt kutusu yok."
            return try {
                val intent = Intent()
                val bundle = Bundle()
                bundle.putCharSequence(inputs[0].resultKey, text)
                RemoteInput.addResultsToIntent(inputs, intent, bundle)
                a.actionIntent.send(context, 0, intent)
                "Gönderildi: $lastTitle kişisine \"$text\""
            } catch (e: Exception) {
                "HATA: ${e.message}"
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.instagram.android") return
        val sb = StringBuilder()
        try {
            val n = sbn.notification
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            sb.append("[$time] id=${sbn.id} tag=${sbn.tag}\n")
            sb.append("Grup özeti: ${(n.flags and Notification.FLAG_GROUP_SUMMARY) != 0}\n")
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)
            sb.append("Başlık: $title\n")
            sb.append("Metin: ${n.extras.getCharSequence(Notification.EXTRA_TEXT)}\n")

            var found = false

            val acts = n.actions
            sb.append("Normal eylem sayısı: ${acts?.size ?: 0}\n")
            acts?.forEach { a ->
                val c = a.remoteInputs?.size ?: 0
                if (c > 0) {
                    found = true
                    lastAction = a
                    lastTitle = title?.toString()
                }
                sb.append("  - ${a.title} | yanıt kutusu: $c\n")
            }

            val wear = NotificationCompat.WearableExtender(n).actions
            sb.append("Saat eylem sayısı: ${wear.size}\n")
            wear.forEach { a ->
                val c = a.remoteInputs?.size ?: 0
                if (c > 0) found = true
                sb.append("  - ${a.title} | yanıt kutusu: $c\n")
            }

            sb.append(
                if (found) "SONUÇ: YANIT EYLEMİ VAR\n"
                else "SONUÇ: yanıt eylemi YOK\n"
            )
        } catch (e: Exception) {
            sb.append("HATA: ${e.message}\n")
        }
        sb.append("--------\n")

        val prefs = getSharedPreferences("diag", MODE_PRIVATE)
        val old = prefs.getString("log", "") ?: ""
        prefs.edit().putString("log", (sb.toString() + old).take(8000)).apply()
    }
}
