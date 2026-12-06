package com.kdm.diag

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class RootActivity : Activity() {

    private lateinit var out: TextView

    private fun su(cmd: String): String {
        return try {
            val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
            p.inputStream.bufferedReader().readText()
        } catch (e: Exception) {
            "su çalışmadı: ${e.message}"
        }
    }

    private fun run(title: String, cmd: String) {
        out.append("\n> $title\n")
        Thread {
            val r = su(cmd).take(6000)
            runOnUiThread { out.append(r + "\n") }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
        }
        out = TextView(this).apply {
            textSize = 12f
            setTextIsSelectable(true)
            text = "Root araçları. Root izni isteği çıkarsa onay ver."
        }

        fun btn(label: String, onClick: () -> Unit) {
            root.addView(Button(this).apply {
                text = label
                setOnClickListener { onClick() }
            })
        }

        btn("Root testi") { run("id", "id") }
        btn("Bildirim erişimini otomatik ver") {
            run(
                "allow_listener",
                "cmd notification allow_listener com.kdm.diag/com.kdm.diag.DmListener && echo tamam"
            )
        }
        btn("Arka plan kısıtlarını kaldır") {
            run(
                "arka plan",
                "dumpsys deviceidle whitelist +com.kdm.diag; " +
                    "cmd appops set com.kdm.diag RUN_ANY_IN_BACKGROUND allow; " +
                    "cmd appops set com.kdm.diag RUN_IN_BACKGROUND allow; " +
                    "am set-standby-bucket com.kdm.diag active; echo tamam"
            )
        }
        btn("Instagram klasörünü incele (sadece dosya adları)") {
            run(
                "instagram dosyaları",
                "ls -la /data/data/com.instagram.android/ ; " +
                    "echo ---databases--- ; " +
                    "ls -la /data/data/com.instagram.android/databases/"
            )
        }

        root.addView(
            ScrollView(this).apply { addView(out) },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )
        setContentView(root)
    }
}
