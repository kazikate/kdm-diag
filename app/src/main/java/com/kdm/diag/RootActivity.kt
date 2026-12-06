package com.kdm.diag

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class RootActivity : Activity() {

    private lateinit var out: TextView
    private lateinit var pkg: EditText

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

    private fun hideOn(): Boolean =
        getSharedPreferences(DmListener.PREFS, MODE_PRIVATE)
            .getBoolean(DmListener.KEY_HIDE, false)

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
        pkg = EditText(this).apply {
            setText("com.instagram.android")
            hint = "paket adı"
        }

        fun btn(label: String, onClick: (Button) -> Unit): Button {
            val b = Button(this).apply { text = label }
            b.setOnClickListener { onClick(b) }
            root.addView(b)
            return b
        }

        fun hideLabel() =
            "Resmi bildirimi panelden gizle: " + (if (hideOn()) "AÇIK" else "KAPALI")

        btn(hideLabel()) { b ->
            val now = !hideOn()
            getSharedPreferences(DmListener.PREFS, MODE_PRIVATE).edit()
                .putBoolean(DmListener.KEY_HIDE, now).apply()
            b.text = hideLabel()
            out.append(
                "\nGizleme " + (if (now) "açıldı. Yeni gelen DM bildirimlerine uygulanır."
                else "kapandı.") + "\n"
            )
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
        btn("Instagram/Piko paketlerini bul") {
            run("paketler", "pm list packages | grep -iE 'insta|piko'")
        }

        root.addView(pkg)
        btn("Paket klasörünü incele (sadece dosya adları)") {
            val p = pkg.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p)) {
                out.append("\nGeçersiz paket adı\n")
            } else {
                run(
                    "$p klasörü",
                    "ls -la /data/data/$p/ ; echo ---databases--- ; " +
                        "ls -la /data/data/$p/databases/ ; echo ---baslik--- ; " +
                        "for f in /data/data/$p/databases/*; do " +
                        "echo \"\$f \$(stat -c %s \"\$f\" 2>/dev/null) " +
                        "\$(head -c 15 \"\$f\" 2>/dev/null | tr -c '[:print:]' '.')\"; done"
                )
            }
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
