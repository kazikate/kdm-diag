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
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class DmListener : NotificationListenerService() {

    companion object {
        const val PREFS = "kdm"
        // 0 = kapalı, 3 = tıklanmış gibi göster (root)
        const val KEY_MODE = "hide_mode"
        private const val IG = "com.instagram.android"

        private val actions = ConcurrentHashMap<String, Notification.Action>()
        private val likes = ConcurrentHashMap<String, Notification.Action>()
        private val likeRegex = Regex("like|be[gğ]en|heart", RegexOption.IGNORE_CASE)
        @Volatile
        private var lastKey: String? = null
        var onChange: (() -> Unit)? = null

        // ---- olay günlüğü (mesaj içeriği yok) ----
        private val logBuf = ArrayDeque<String>()
        private val logFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

        @Synchronized
        fun dlog(s: String) {
            logBuf.addLast(logFmt.format(Date()) + " " + s)
            while (logBuf.size > 200) logBuf.removeFirst()
        }

        @Synchronized
        fun logText(n: Int = 60): String = logBuf.toList().takeLast(n).joinToString("\n")

        @Synchronized
        fun logClear() {
            logBuf.clear()
        }

        // Test: son DM bildirimine sistem tıklaması gönderir (Instagram açılmaz)
        fun clickLastKey(ctx: Context): String {
            val k = lastKey ?: return "Kayıtlı bildirim yok. Önce bir DM al."
            return if (RootClickClient.click(ctx, k)) {
                "Tıklama isteği gönderildi. Günlüğe bak."
            } else {
                "Root süreci başlatılamadı. Günlüğe bak."
            }
        }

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

    private fun hideMode(): Int =
        if (getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_MODE, 0) == 3) 3 else 0

    private fun shortTag(sbn: StatusBarNotification): String =
        "id=${sbn.id} tag=..${(sbn.tag ?: "").takeLast(8)}"

    // Sisteme "bildirime tıklandı" bildirir: bildirim kalkar, Instagram'a silme sinyali gitmez
    private fun clickNow(sbn: StatusBarNotification) {
        val ok = RootClickClient.click(this, sbn.key)
        dlog("TIKLAMA " + (if (ok) "istendi " else "GONDERILEMEDI ") + shortTag(sbn))
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        dlog("BAGLANDI")
        RootClickClient.warmUp(this)
        try {
            activeNotifications?.forEach { handle(it) }
        } catch (e: Exception) {
            // sessizce geç
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == IG) {
            dlog("GELDI ${shortTag(sbn)} actions=${sbn.notification.actions?.size ?: 0}")
            RootClickClient.warmUp(this)
        }
        handle(sbn)
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap,
        reason: Int
    ) {
        if (sbn.packageName == IG) {
            // 1 = tıklama, 2 = kaydırma, 8 = uygulama, 10 = dinleyici (biz)
            dlog("KALDIRILDI reason=$reason ${shortTag(sbn)}")
        }
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName != IG) return
        try {
            val n = sbn.notification
            val mode = hideMode()

            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
                if (mode == 3) clickNow(sbn)
                return
            }
            val tag = sbn.tag ?: return
            if (!tag.startsWith("direct")) return

            // Hesap kimliğimizi bildirim etiketinden öğren ("direct|<id>;thread_id:...")
            Regex("direct\\|(\\d+);").find(tag)?.groupValues?.get(1)?.let { id ->
                val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
                if (prefs.getString("my_id", null) != id) {
                    prefs.edit().putString("my_id", id).apply()
                }
            }

            val thread = Regex("thread_id:(\\d+)").find(tag)?.groupValues?.get(1) ?: tag
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
                ?: "Instagram"
            lastKey = sbn.key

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

            // Eylemler kaydedildi: bildirimi hemen "tıklanmış" yap, paneldeki süreyi kısalt
            if (mode == 3) clickNow(sbn)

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
