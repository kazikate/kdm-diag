package com.kdm.diag

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

class DmListener : NotificationListenerService() {

    companion object {
        private val actions = ConcurrentHashMap<String, Notification.Action>()
        private val likes = ConcurrentHashMap<String, Notification.Action>()
        private val likeRegex = Regex("like|be[gğ]en|heart", RegexOption.IGNORE_CASE)
        var onChange: (() -> Unit)? = null

        fun sendReply(context: Context, thread: String, text: String): String? {
            val a = actions[thread]
                ?: return "Bu sohbet için yanıt eylemi yok. Yeni bir mesaj gelince açılır."
            val inputs = a.remoteInputs
            if (inputs == null || inputs.isEmpty()) return "Yanıt kutusu yok."
            return try {
                val intent = Intent()
                val bundle = Bundle()
                bundle.putCharSequence(inputs[0].resultKey, text)
                RemoteInput.addResultsToIntent(inputs, intent, bundle)
                a.actionIntent.send(context, 0, intent)
                null
            } catch (e: Exception) {
                "HATA: ${e.message}"
            }
        }

        fun sendLike(thread: String): String? {
            val a = likes[thread]
                ?: return "Bu sohbet için beğeni eylemi yok. Yeni bir mesaj gelince açılır."
            return try {
                a.actionIntent.send()
                null
            } catch (e: Exception) {
                "HATA: ${e.message}"
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.instagram.android") return
        try {
            val n = sbn.notification
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
            val tag = sbn.tag ?: return
            if (!tag.startsWith("direct")) return

            val thread = Regex("thread_id:(\\d+)").find(tag)?.groupValues?.get(1) ?: tag
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                ?: "Instagram"

            val others = ArrayList<Notification.Action>()
            n.actions?.forEach { a ->
                if (a.remoteInputs?.isNotEmpty() == true) actions[thread] = a else others.add(a)
            }
            val like = if (others.size == 1) {
                others[0]
            } else {
                others.firstOrNull { likeRegex.containsMatchIn(it.title?.toString() ?: "") }
            }
            if (like != null) likes[thread] = like

            val store = Store.get(this)
            val style = NotificationCompat.MessagingStyle
                .extractMessagingStyleFromNotification(n)
            val me = style?.user?.name?.toString()

            if (style != null && style.messages.isNotEmpty()) {
                for (m in style.messages) {
                    val body = m.text?.toString() ?: continue
                    val pn = m.person?.name?.toString()
                    if (pn != null && pn == me) continue
                    val ts = if (m.timestamp > 0) m.timestamp else sbn.postTime
                    store.add(thread, title, pn ?: title, body, ts, false)
                }
            } else {
                val body = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                if (body != null) store.add(thread, title, title, body, sbn.postTime, false)
            }

            saveAvatar(thread, n, store)
            store.purge()
            onChange?.invoke()
        } catch (e: Exception) {
            // sessizce geç
        }
    }

    private fun saveAvatar(thread: String, n: Notification, store: Store) {
        try {
            if (!store.avatarStale(thread)) return
            val icon = n.getLargeIcon() ?: return
            val d = icon.loadDrawable(this) ?: return
            val size = 96
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, size, size)
            d.draw(Canvas(bmp))
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
            store.setAvatar(thread, out.toByteArray())
        } catch (e: Exception) {
            // avatar alınamazsa baş harf kalır
        }
    }
}
