package com.kdm.diag

import android.content.Context
import java.io.BufferedWriter
import java.lang.Process

// Root sürecini bir kez başlatır, bildirim anahtarlarını ona yollar.
object RootClickClient {
    private var proc: Process? = null
    private var writer: BufferedWriter? = null

    @Synchronized
    private fun ensure(ctx: Context): Boolean {
        val p = proc
        if (p != null && p.isAlive && writer != null) return true
        return try {
            val apk = ctx.applicationInfo.sourceDir
            val cmd = "CLASSPATH=$apk exec app_process /system/bin com.kdm.diag.RootClick"
            val np = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
            proc = np
            writer = np.outputStream.bufferedWriter()
            Thread {
                try {
                    np.inputStream.bufferedReader().forEachLine { DmListener.dlog("ROOT: $it") }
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
