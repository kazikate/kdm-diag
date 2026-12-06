package com.kdm.diag

import android.os.IBinder
import java.io.BufferedReader
import java.io.InputStreamReader

// Root olarak app_process ile çalışır. Satır satır bildirim anahtarı okur,
// her biri için sisteme "bildirime tıklandı" bilgisi gönderir (Instagram açılmaz).
object RootClick {

    private fun say(s: String) {
        System.out.println(s)
        System.out.flush()
    }

    @JvmStatic
    fun main(args: Array<String>) {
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
                return
            }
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
        } catch (e: Throwable) {
            say("HATA baslatma: $e")
        }
    }
}
