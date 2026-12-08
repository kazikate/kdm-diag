package com.kdm.diag

import android.app.Activity
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

class RootActivity : Activity() {

    private lateinit var out: TextView
    private lateinit var pkg: EditText
    private lateinit var dbName: EditText
    private lateinit var myId: EditText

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

    // Veritabanını root ile kendi önbelleğimize kopyalar, blok içinde okur, kopyayı siler
    private fun withDb(p: String, f: String, block: (SQLiteDatabase) -> String): String {
        val dir = File(cacheDir, "dbcopy")
        return try {
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val d = dir.absolutePath
            val src = "/proc/1/root/data/data/$p/databases/$f"
            val r = su(
                "stat -c '%n %y %s' \"$src\" \"$src-wal\" \"$src-shm\" 2>&1; " +
                    "for s in '' -wal -shm; do cp \"$src\$s\" \"$d/$f\$s\" 2>/dev/null; done; " +
                    "chmod 666 \"$d\"/* 2>/dev/null"
            )
            val file = File(dir, f)
            if (!file.exists()) return "kopya alinamadi:\n$r"
            val db = SQLiteDatabase.openDatabase(
                file.path, null, SQLiteDatabase.OPEN_READWRITE
            )
            try {
                "dosya zamanlari:\n$r\n" + block(db)
            } finally {
                db.close()
            }
        } catch (e: Exception) {
            "HATA ($f): ${e.message}"
        } finally {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    // Sadece tablo ve sütun adları, satır sayısı
    private fun dbSchema(p: String, f: String): String = withDb(p, f) { db ->
        val sb = StringBuilder()
        db.rawQuery(
            "SELECT name FROM sqlite_master " +
                "WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val t = c.getString(0)
                var n = -1L
                try {
                    n = DatabaseUtils.queryNumEntries(db, "\"$t\"")
                } catch (e: Exception) {
                    // sayılamadı
                }
                val cols = ArrayList<String>()
                db.rawQuery("PRAGMA table_info(\"$t\")", null).use { pc ->
                    while (pc.moveToNext()) cols.add(pc.getString(1))
                }
                sb.append("$t ($n satir): ${cols.joinToString(", ")}\n")
            }
        }
        sb.toString()
    }

    private fun rows(
        db: SQLiteDatabase,
        title: String,
        sql: String,
        args: Array<String>? = null
    ): String {
        val sb = StringBuilder("# $title\n")
        try {
            db.rawQuery(sql, args).use { c ->
                while (c.moveToNext()) {
                    val parts = ArrayList<String>()
                    for (i in 0 until c.columnCount) parts.add(c.getString(i) ?: "null")
                    sb.append(parts.joinToString(" | ")).append("\n")
                }
            }
        } catch (e: Exception) {
            sb.append("HATA: ${e.message}\n")
        }
        return sb.toString()
    }

    // Mesaj içeriği OKUNMAZ: sadece sayılar, türler, biçimler
    private fun dbFormat(p: String, id: String): String =
        withDb(p, "piko_dm_vault.db") { db ->
            val sb = StringBuilder("simdi (ms): ${System.currentTimeMillis()}\n")
            sb.append(
                rows(
                    db, "toplam | silinmis | en eski ts | en yeni ts",
                    "SELECT COUNT(*), SUM(is_deleted), MIN(timestamp), MAX(timestamp) " +
                        "FROM saved_messages"
                )
            )
            sb.append(
                rows(
                    db, "tipler: timestamp | thread_id | sender_id | thread_id uzunlugu | adet",
                    "SELECT typeof(timestamp), typeof(thread_id), typeof(sender_id), " +
                        "length(thread_id), COUNT(*) FROM saved_messages GROUP BY 1, 2, 3, 4"
                )
            )
            sb.append(
                rows(
                    db, "message_type dagilimi",
                    "SELECT message_type, COUNT(*) FROM saved_messages " +
                        "GROUP BY message_type ORDER BY 2 DESC"
                )
            )
            sb.append(
                rows(
                    db, "benim mesajlarim ($id): adet | en yeni ts",
                    "SELECT COUNT(*), MAX(timestamp) FROM saved_messages " +
                        "WHERE CAST(sender_id AS TEXT) = ?",
                    arrayOf(id)
                )
            )
            sb.append(
                rows(
                    db, "son 10 sohbet: thread_id son 8 hane | mesaj | benim | en yeni ts",
                    "SELECT SUBSTR(thread_id, -8), COUNT(*), " +
                        "SUM(CASE WHEN CAST(sender_id AS TEXT) = ? THEN 1 ELSE 0 END), " +
                        "MAX(timestamp) FROM saved_messages " +
                        "GROUP BY thread_id ORDER BY MAX(timestamp) DESC LIMIT 10",
                    arrayOf(id)
                )
            )
            sb.toString()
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
        dbName = EditText(this).apply {
            setText("piko_dm_vault.db")
            hint = "veritabanı dosya adı"
        }
        myId = EditText(this).apply {
            setText("23423613750")
            hint = "senin hesap kimliğin (sayı)"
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
        root.addView(dbName)
        root.addView(myId)

        btn("Vault format kontrolü (içerik okunmaz)") {
            val p = pkg.text.toString().trim()
            val id = myId.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p) || !Regex("[0-9]+").matches(id)) {
                out.append("\nGeçersiz paket adı ya da hesap kimliği\n")
            } else {
                out.append("\n> vault format kontrolü...\n")
                Thread {
                    val r = dbFormat(p, id)
                    runOnUiThread { out.append(r.take(12000) + "\n") }
                }.start()
            }
        }

        btn("Aday DM veritabanlarını tara (tablo yapısı)") {
            val p = pkg.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p)) {
                out.append("\nGeçersiz paket adı\n")
            } else {
                out.append("\n> aday veritabanları taranıyor...\n")
                Thread {
                    val sb = StringBuilder()
                    for (f in listOf("piko_dm_vault.db", "direct.db")) {
                        sb.append("=== $f ===\n").append(dbSchema(p, f)).append("\n")
                    }
                    runOnUiThread { out.append(sb.toString().take(12000) + "\n") }
                }.start()
            }
        }

        btn("Tek veritabanının tablo yapısı (dosya adı kutusu)") {
            val p = pkg.text.toString().trim()
            val f = dbName.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p) || !Regex("[A-Za-z0-9._-]+").matches(f)) {
                out.append("\nGeçersiz paket ya da dosya adı\n")
            } else {
                out.append("\n> $f taranıyor...\n")
                Thread {
                    val r = dbSchema(p, f)
                    runOnUiThread { out.append(r.take(12000) + "\n") }
                }.start()
            }
        }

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
