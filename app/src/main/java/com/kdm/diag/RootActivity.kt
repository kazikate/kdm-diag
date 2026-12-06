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
            val r = su(cmd).take(12000)
            runOnUiThread { out.append(r + "\n") }
        }.start()
    }

    private fun mode(): Int =
        if (getSharedPreferences(DmListener.PREFS, MODE_PRIVATE)
                .getInt(DmListener.KEY_MODE, 0) == 3
        ) 3 else 0

    private fun modeLabel(m: Int): String = if (m == 3) "TIKLANMIŞ GİBİ (root)" else "KAPALI"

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
            setText("com.instagram.android.piko")
            hint = "paket adı"
        }

        fun btn(label: String, onClick: (Button) -> Unit): Button {
            val b = Button(this).apply { text = label }
            b.setOnClickListener { onClick(b) }
            root.addView(b)
            return b
        }

        fun hideLabel() = "Resmi bildirimi gizle: " + modeLabel(mode())

        btn("Son bildirime sistem tıklaması gönder (test)") {
            out.append("\n" + DmListener.clickLastKey(this) + "\n")
        }
        btn("Olay günlüğünü göster") {
            out.append("\n--- günlük ---\n" + DmListener.logText() + "\n")
        }
        btn("Günlüğü temizle") {
            DmListener.logClear()
            out.append("\nGünlük temizlendi.\n")
        }
        btn(hideLabel()) { b ->
            val next = if (mode() == 3) 0 else 3
            getSharedPreferences(DmListener.PREFS, MODE_PRIVATE).edit()
                .putInt(DmListener.KEY_MODE, next).apply()
            b.text = hideLabel()
            out.append(
                "\nGizleme: " + modeLabel(next) + ". Yeni gelen DM bildirimlerine uygulanır.\n"
            )
        }
        btn("Ertelenmiş bildirimleri geri getir (root)") {
            run(
                "unsnooze",
                "dumpsys notification --noredact | " +
                    "grep -o '[0-9]*|com.instagram.android|[^ ,)]*' | sort -u | " +
                    "while read k; do echo \"unsnooze: \$k\"; " +
                    "cmd notification unsnooze \"\$k\" < /dev/null; done; echo bitti"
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

        btn("Mount alanı testi") {
            run(
                "mount alanı",
                "echo \"benim alan: \$(readlink /proc/self/ns/mnt)\"; " +
                    "echo \"init alani: \$(readlink /proc/1/ns/mnt)\"; " +
                    "echo \"gorunen data klasoru sayisi: \$(ls /data/data 2>&1 | wc -l)\"; " +
                    "echo \"init alaninda sayi: \$(ls /proc/1/root/data/data 2>&1 | wc -l)\"; " +
                    "echo ---init alaninda insta/piko---; " +
                    "ls /proc/1/root/data/data 2>&1 | grep -iE 'insta|piko'"
            )
        }

        btn("DM veritabanı adayları (kutudaki paket)") {
            val p = pkg.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p)) {
                out.append("\nGeçersiz paket adı\n")
            } else {
                run(
                    "$p DM adayları",
                    "P=$p; B=/proc/1/root/data/data/\$P; " +
                        "echo ---adaylar---; " +
                        "find \"\$B\" -type f \\( -iname '*msys*' -o -iname '*direct*' " +
                        "-o -iname '*thread*' -o -iname '*messag*' -o -iname '*inbox*' " +
                        "-o -iname '*mailbox*' \\) 2>/dev/null | " +
                        "grep -vE -- '-(wal|shm|journal)\$' | head -40 | " +
                        "while read f; do echo \"\$f \$(stat -c %s \"\$f\" 2>/dev/null) " +
                        "\$(head -c 15 \"\$f\" 2>/dev/null | tr -c '[:print:]' '.')\"; done; " +
                        "echo ---diger veritabanlari---; " +
                        "ls \"\$B/databases\" | grep -vE -- '-(wal|shm|journal)\$' | " +
                        "grep -viE 'clips_|content_filter|dcp_|crypto_db|GalleryMedia'"
                )
            }
        }

        btn("Paketin verisi nerede? (kutudaki paket adı)") {
            val p = pkg.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p)) {
                out.append("\nGeçersiz paket adı\n")
            } else {
                run(
                    "$p nerede",
                    "pm list users; echo ---paket-her-kullanici---; " +
                        "for u in \$(pm list users | grep -o 'UserInfo{[0-9]*' | grep -o '[0-9]*'); do " +
                        "echo \"kullanici \$u:\"; " +
                        "pm list packages --user \$u | grep -iE \"$p|piko\"; done; " +
                        "echo ---paket yollari---; " +
                        "pm list packages -f | grep -iE \"$p|piko\"; " +
                        "echo ---klasorler---; " +
                        "find /data/user /data/user_de -maxdepth 2 " +
                        "\\( -name \"$p\" -o -iname '*piko*' \\) 2>/dev/null"
                )
            }
        }

        btn("Paket klasörünü incele (sadece dosya adları)") {
            val p = pkg.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p)) {
                out.append("\nGeçersiz paket adı\n")
            } else {
                run(
                    "$p klasörü",
                    "P=$p; for base in /data/data /data/user/0 /proc/1/root/data/data " +
                        "/proc/1/root/data/user/0 /data_mirror/data_ce/null/0; do " +
                        "if [ -d \"\$base/\$P\" ]; then " +
                        "echo \"KLASOR: \$base/\$P\"; " +
                        "echo ---databases-wal-shm-haric---; " +
                        "ls -la \"\$base/\$P/databases/\" | grep -vE -- '-(wal|shm|journal)\$'; " +
                        "echo ---baslik---; " +
                        "for f in \"\$base/\$P/databases/\"*; do " +
                        "case \"\$f\" in *-wal|*-shm|*-journal) continue;; esac; " +
                        "echo \"\$f \$(stat -c %s \"\$f\" 2>/dev/null) " +
                        "\$(head -c 15 \"\$f\" 2>/dev/null | tr -c '[:print:]' '.')\"; done; " +
                        "FOUND=1; break; fi; done; " +
                        "[ -z \"\$FOUND\" ] && echo hicbir-yolda-bulunamadi"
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
