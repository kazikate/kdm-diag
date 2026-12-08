package com.kdm.diag

import android.content.Context
import java.io.BufferedWriter
import java.io.File
import java.lang.Process

// Root sürecini başlatır: bildirim tıklaması + Piko direct.db izleme
object RootClickClient {
    private const val PIKO = "com.instagram.android.piko"
    private var proc: Process? = null
    private var writer: BufferedWriter? = null
    private var lastAttempt = 0L

    @Synchronized
    private fun ensure(ctx: Context): Boolean {
        val p = proc
        if (p != null && p.isAlive && writer != null) return true
        val now = System.currentTimeMillis()
        if (now - lastAttempt < 5000) return false
        lastAttempt = now
        return try {
            val app = ctx.applicationContext
            val apk = app.applicationInfo.sourceDir
            val src = "/proc/1/root/data/data/$PIKO/databases"
            val dst = File(app.cacheDir, "direct_copy").absolutePath
            val cmd = "CLASSPATH=$apk exec app_process /system/bin " +
                "com.kdm.diag.RootClick '$src' '$dst'"
            val np = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
            proc = np
            writer = np.outputStream.bufferedWriter()
            Thread {
                try {
                    np.inputStream.bufferedReader().forEachLine { line ->
                        if (line.startsWith("DIRECT_UPDATED")) {
                            DirectImporter.importMine(app, line.substringAfter(' ', "a").trim())
                        } else {
                            DmListener.dlog("ROOT: $line")
                        }
                    }
                } catch (e: Exception) {
                    // süreç kapandı
                }
                DmListener.dlog("ROOT süreci kapandı")
            }.start()
            DmListener.dlog("ROOT süreci başlatıldı")
            true
        } catch (e: Exception) {
            DmListener.dlog("ROOT başlatılamadı: ${e.message}")
            false
        }
    }

    // Root süreci hazır değilse başlatmayı dener (geçici root için)
    fun warmUp(ctx: Context) {
        ensure(ctx)
    }

    @Synchronized
    fun click(ctx: Context, key: String): Boolean {
        if (!ensure(ctx)) return false
        return try {
            val w = writer!!
            w.write(key)
            w.newLine()
            w.flush()
            true
        } catch (e: Exception) {
            proc?.destroy()
            proc = null
            writer = null
            DmListener.dlog("ROOT yazma hatası: ${e.message}")
            false
        }
    }
}
