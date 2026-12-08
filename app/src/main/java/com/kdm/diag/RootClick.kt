package com.kdm.diag

import android.os.IBinder
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader

// Root olarak app_process ile çalışır.
// 1) stdin'den bildirim anahtarı okur, sisteme "bildirime tıklandı" bildirir.
// 2) Piko'nun direct.db dosyasını izler, değişince uygulamanın önbelleğine kopyalar.
object RootClick {

    private fun say(s: String) {
        System.out.println(s)
        System.out.flush()
    }

    private fun open(f: File) {
        f.setReadable(true, false)
        f.setWritable(true, false)
        f.setExecutable(true, false)
    }

    private fun copy(src: File, dst: File) {
        FileInputStream(src).use { i -> FileOutputStream(dst).use { o -> i.copyTo(o) } }
        dst.setReadable(true, false)
        dst.setWritable(true, false)
    }

    private fun startWatcher(srcDir: String, dstDir: String) {
        Thread {
            val names = arrayOf("direct.db", "direct.db-wal", "direct.db-shm")
            var last = ""
            var flip = false
            val base = File(dstDir)
            base.mkdirs()
            open(base)
            say("IZLEME basladi")
            while (true) {
                try {
                    val sig = names.joinToString("|") { n ->
                        val f = File(srcDir, n)
                        if (f.exists()) "${f.lastModified()}:${f.length()}" else "-"
                    }
                    if (sig != last) {
                        last = sig
                        flip = !flip
                        val d = File(base, if (flip) "a" else "b")
                        d.mkdirs()
                        open(d)
                        d.listFiles()?.forEach { it.delete() }
                        for (n in arrayOf("direct.db-wal", "direct.db-shm", "direct.db")) {
                            val s = File(srcDir, n)
                            if (s.exists()) copy(s, File(d, n))
                        }
                        say("DIRECT_UPDATED " + d.name)
                    }
                } catch (e: Throwable) {
                    say("IZLEME hata: $e")
                }
                try {
                    Thread.sleep(1000)
                } catch (e: InterruptedException) {
                    return@Thread
                }
            }
        }.start()
    }

    @JvmStatic
    fun main(args: Array<String>) {
        if (args.size >= 2) startWatcher(args[0], args[1])
        try {
            val sm = Class.forName("android.os.ServiceManager")
            val binder = sm.getMethod("getService", String::class.java)
                .invoke(null, "statusbar") as IBinder
            val stub = Class.forName("com.android.internal.statusbar.IStatusBarService\$Stub")
            val svc = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
            val nvCls = Class.forName("com.android.internal.statusbar.NotificationVisibility")

            val obtain = nvCls.methods.firstOrNull {
                it.name == "obtain" && it.parameterTypes.size == 4 &&
                    it.parameterTypes[0] == String::class.java &&
                    it.parameterTypes[1] == Int::class.javaPrimitiveType &&
                    it.parameterTypes[2] == Int::class.javaPrimitiveType &&
                    it.parameterTypes[3] == Boolean::class.javaPrimitiveType
            }
            val click = svc.javaClass.methods.firstOrNull {
                it.name == "onNotificationClick" && it.parameterTypes.size == 2
            }
            if (obtain == null || click == null) {
                say("HATA yontem bulunamadi obtain=${obtain != null} click=${click != null}")
            } else {
                say("HAZIR")
                val reader = BufferedReader(InputStreamReader(System.`in`))
                while (true) {
                    val key = reader.readLine() ?: break
                    if (key.isBlank()) continue
                    try {
                        val nv = obtain.invoke(null, key, 0, 1, true)
                        click.invoke(svc, key, nv)
                        say("OK ..." + key.takeLast(14))
                    } catch (e: Exception) {
                        say("HATA " + (e.cause?.toString() ?: e.toString()))
                    }
                }
            }
        } catch (e: Throwable) {
            say("HATA baslatma: $e")
        }
        // stdin kapandıysa (uygulama öldüyse) izleyici de dursun
        System.exit(0)
    }
}
