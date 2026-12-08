package com.kdm.diag

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

class RootActivity : Activity() {

    private lateinit var out: TextView
    private lateinit var outScroll: ScrollView
    private lateinit var pkg: EditText
    private lateinit var dbName: EditText
    private lateinit var myId: EditText

    private fun say(s: String) {
        out.append(s)
        outScroll.post { outScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun su(cmd: String): String {
        return try {
            val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
            p.inputStream.bufferedReader().readText()
        } catch (e: Exception) {
            "su çalışmadı: ${e.message}"
        }
    }

    private fun run(title: String, cmd: String) {
        say("\n> $title\n")
        Thread {
            val r = su(cmd).take(12000)
            runOnUiThread { say(r + "\n") }
        }.start()
    }

    // Veritabanını root ile kendi önbelleğimize kopyalar, blok içinde okur, kopyayı siler
    private fun withDb(
        p: String,
        f: String,
        verbose: Boolean = true,
        block: (SQLiteDatabase) -> String
    ): String {
        val dir = File(cacheDir, "dbcopy_$f")
        return try {
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val d = dir.absolutePath
            val src = "/proc/1/root/data/data/$p/databases/$f"
            val r = su(
                (if (verbose) "stat -c '%n %y %s' \"$src\" \"$src-wal\" \"$src-shm\" 2>&1; " else "") +
                    "for s in '' -wal -shm; do cp \"$src\$s\" \"$d/$f\$s\" 2>/dev/null; done; " +
                    "chmod 666 \"$d\"/* 2>/dev/null"
            )
            val file = File(dir, f)
            if (!file.exists()) return "kopya alinamadi:\n$r"
            val db = SQLiteDatabase.openDatabase(
                file.path, null, SQLiteDatabase.OPEN_READWRITE
            )
            try {
                (if (verbose) "dosya zamanlari:\n$r\n" else "") + block(db)
            } finally {
                db.close()
            }
        } catch (e: Exception) {
            "HATA ($f): ${e.message}"
        } finally {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun lines(db: SQLiteDatabase, sql: String, args: Array<String>? = null): List<String> {
        val res = ArrayList<String>()
        try {
            db.rawQuery(sql, args).use { c ->
                while (c.moveToNext()) {
                    val parts = ArrayList<String>()
                    for (i in 0 until c.columnCount) parts.add(c.getString(i) ?: "null")
                    res.add(parts.joinToString(" | "))
                }
            }
        } catch (e: Exception) {
            res.add("HATA: ${e.message}")
        }
        return res
    }

    private fun rows(
        db: SQLiteDatabase,
        title: String,
        sql: String,
        args: Array<String>? = null
    ): String = "# $title\n" + lines(db, sql, args).joinToString("\n") + "\n"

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

    // Gönderilen mesajların hangi kaynakta, hangi kimlikle durduğunu anlamak için
    // (mesaj içeriği OKUNMAZ, kullanıcı adları sadece ilk 3 harf)
    private fun sourceCheck(p: String, id: String): String {
        val sb = StringBuilder("=== VAULT (piko_dm_vault.db) ===\n")
        sb.append(
            withDb(p, "piko_dm_vault.db", false) { db ->
                val s = StringBuilder()
                s.append(
                    rows(
                        db,
                        "en cok sohbette gorunen gonderenler: sender_id | sohbet | mesaj | ad",
                        "SELECT s.sender_id, COUNT(DISTINCT s.thread_id), COUNT(*), " +
                            "COALESCE(SUBSTR(u.username,1,3) || '***(' || LENGTH(u.username) || ')', '?') " +
                            "FROM saved_messages s LEFT JOIN user_directory u " +
                            "ON u.sender_id = s.sender_id " +
                            "GROUP BY s.sender_id ORDER BY 2 DESC LIMIT 6"
                    )
                )
                s.append(
                    rows(
                        db,
                        "bilinen hesap kimlikleri gonderen olarak: sender_id | adet",
                        "SELECT sender_id, COUNT(*) FROM saved_messages " +
                            "WHERE CAST(sender_id AS TEXT) IN " +
                            "('$id','101482511311886','17844759534150091','17846283339598535'," +
                            "'64428614090','77902382534') GROUP BY sender_id"
                    )
                )
                s.toString()
            }
        )
        sb.append("\n=== DIRECT (direct.db) ===\n")
        sb.append(
            withDb(p, "direct.db", false) { db ->
                val s = StringBuilder()
                s.append(
                    rows(
                        db, "toplam | en eski ts | en yeni ts",
                        "SELECT COUNT(*), MIN(timestamp), MAX(timestamp) FROM messages"
                    )
                )
                s.append(
                    rows(
                        db, "message sutunu: tip | ilk 2 bayt (hex) | adet",
                        "SELECT typeof(message), hex(substr(message,1,2)), COUNT(*) " +
                            "FROM messages GROUP BY 1, 2"
                    )
                )
                s.append(
                    rows(
                        db, "message_type dagilimi",
                        "SELECT message_type, COUNT(*) FROM messages GROUP BY 1 ORDER BY 2 DESC"
                    )
                )
                s.append(
                    rows(
                        db, "user_id dagilimi",
                        "SELECT user_id, COUNT(*) FROM messages GROUP BY 1"
                    )
                )
                s.append(
                    rows(
                        db, "JSON anahtarlari (varsa)",
                        "SELECT DISTINCT j.key FROM messages m, " +
                            "json_each(CAST(m.message AS TEXT)) j LIMIT 60"
                    )
                )
                s.append(
                    rows(
                        db, "JSON user_id = ben ($id): toplam | benim",
                        "SELECT COUNT(*), SUM(CAST(json_extract(CAST(message AS TEXT), " +
                            "'\$.user_id') AS TEXT) = ?) FROM messages",
                        arrayOf(id)
                    )
                )
                s.append(
                    rows(
                        db, "son 8 sohbet: thread son 8 hane | mesaj | en yeni ts",
                        "SELECT SUBSTR(thread_id, -8), COUNT(*), MAX(timestamp) " +
                            "FROM messages GROUP BY thread_id ORDER BY MAX(timestamp) DESC LIMIT 8"
                    )
                )
                s.toString()
            }
        )
        return sb.toString()
    }

    // Piko'dan mesaj gönderirken hangi veritabanında ne değiştiğini gösterir (içerik yok)
    private fun watchChanges(p: String, seconds: Int) {
        var prev = ""
        val ticks = seconds / 2
        for (i in 0..ticks) {
            val v = withDb(p, "piko_dm_vault.db", false) { db ->
                lines(db, "SELECT COUNT(*), MAX(timestamp) FROM saved_messages")
                    .joinToString() + "\n   son3 (id | tip | gonderen | thread son4 | ts): " +
                    lines(
                        db,
                        "SELECT id, message_type, sender_id, SUBSTR(thread_id,-4), timestamp " +
                            "FROM saved_messages ORDER BY timestamp DESC, id DESC LIMIT 3"
                    ).joinToString(" ; ")
            }
            val d = withDb(p, "direct.db", false) { db ->
                lines(db, "SELECT COUNT(*), MAX(timestamp) FROM messages")
                    .joinToString() + "\n   son3 (id | tip | user_id | thread son4 | ts | metin uzunlugu): " +
                    lines(
                        db,
                        "SELECT _id, message_type, user_id, SUBSTR(thread_id,-4), timestamp, " +
                            "LENGTH(text) FROM messages ORDER BY timestamp DESC, _id DESC LIMIT 3"
                    ).joinToString(" ; ")
            }
            val sig = "VAULT: $v\nDIRECT: $d"
            if (sig != prev) {
                val t = i * 2
                runOnUiThread { say("\n[t+${t}s]\n$sig\n") }
                prev = sig
            }
            Thread.sleep(2000)
        }
        runOnUiThread { say("\nizleme bitti\n") }
    }

    private fun mode(): Int =
        if (getSharedPreferences(DmListener.PREFS, MODE_PRIVATE)
                .getInt(DmListener.KEY_MODE, 0) == 3
        ) 3 else 0

    private fun modeLabel(m: Int): String = if (m == 3) "TIKLANMIŞ GİBİ (root)" else "KAPALI"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val small = (6 * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }

        out = TextView(this).apply {
            textSize = 12f
            setTextIsSelectable(true)
            text = "Root araçları. Root izni isteği çıkarsa onay ver.\n"
        }
        outScroll = ScrollView(this).apply { addView(out) }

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

        // Düğmeler kendi kaydırılabilir alanında, çıktı alanı sabit ve büyük
        val btnBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val btnScroll = ScrollView(this).apply { addView(btnBox) }

        fun styled(b: Button) {
            b.isAllCaps = false
            b.textSize = 13f
            b.minHeight = 0
            b.minimumHeight = 0
            b.setPadding(small, small, small, small)
        }

        fun btn(label: String, onClick: (Button) -> Unit): Button {
            val b = Button(this).apply { text = label }
            styled(b)
            b.setOnClickListener { onClick(b) }
            btnBox.addView(b)
            return b
        }

        fun hideLabel() = "Resmi bildirimi gizle: " + modeLabel(mode())

        btn("Son bildirime sistem tıklaması gönder (test)") {
            say("\n" + DmListener.clickLastKey(this) + "\n")
        }
        btn("Olay günlüğünü göster") {
            say("\n--- günlük ---\n" + DmListener.logText() + "\n")
        }
        btn("Günlüğü temizle") {
            DmListener.logClear()
            say("\nGünlük temizlendi.\n")
        }
        btn(hideLabel()) { b ->
            val next = if (mode() == 3) 0 else 3
            getSharedPreferences(DmListener.PREFS, MODE_PRIVATE).edit()
                .putInt(DmListener.KEY_MODE, next).apply()
            b.text = hideLabel()
            say("\nGizleme: " + modeLabel(next) + ". Yeni gelen DM bildirimlerine uygulanır.\n")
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
                btn("Root testi + izlemeyi başlat") {
            run("id", "id")
            RootClickClient.warmUp(this)
                }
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

        btnBox.addView(pkg)
        btnBox.addView(dbName)
        btnBox.addView(myId)

        btn("Gönderilen mesaj kaynağı kontrolü (içerik okunmaz)") {
            val p = pkg.text.toString().trim()
            val id = myId.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p) || !Regex("[0-9]+").matches(id)) {
                say("\nGeçersiz paket adı ya da hesap kimliği\n")
            } else {
                say("\n> kaynak kontrolü...\n")
                Thread {
                    val r = sourceCheck(p, id)
                    runOnUiThread { say(r.take(12000) + "\n") }
                }.start()
            }
        }

        btn("Canlı değişim izle (45 sn): bu sürede Piko'dan mesaj gönder") {
            val p = pkg.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p)) {
                say("\nGeçersiz paket adı\n")
            } else {
                say("\n> izleme başladı, şimdi Piko'dan bir mesaj gönder...\n")
                Thread { watchChanges(p, 45) }.start()
            }
        }

        btn("Aday DM veritabanlarını tara (tablo yapısı)") {
            val p = pkg.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p)) {
                say("\nGeçersiz paket adı\n")
            } else {
                say("\n> aday veritabanları taranıyor...\n")
                Thread {
                    val sb = StringBuilder()
                    for (f in listOf("piko_dm_vault.db", "direct.db")) {
                        sb.append("=== $f ===\n").append(dbSchema(p, f)).append("\n")
                    }
                    runOnUiThread { say(sb.toString().take(12000) + "\n") }
                }.start()
            }
        }

        btn("Tek veritabanının tablo yapısı (dosya adı kutusu)") {
            val p = pkg.text.toString().trim()
            val f = dbName.text.toString().trim()
            if (!Regex("[A-Za-z0-9._]+").matches(p) || !Regex("[A-Za-z0-9._-]+").matches(f)) {
                say("\nGeçersiz paket ya da dosya adı\n")
            } else {
                say("\n> $f taranıyor...\n")
                Thread {
                    val r = dbSchema(p, f)
                    runOnUiThread { say(r.take(12000) + "\n") }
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
                say("\nGeçersiz paket adı\n")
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

        // Çıktı araç çubuğu: temizle / kopyala
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val clearBtn = Button(this).apply {
            text = "Çıktıyı temizle"
            styled(this)
            setOnClickListener { out.text = "" }
        }
        val copyBtn = Button(this).apply {
            text = "Çıktıyı kopyala"
            styled(this)
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("k-direct", out.text))
                say("\n(çıktı panoya kopyalandı)\n")
            }
        }
        bar.addView(clearBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(copyBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        root.addView(btnScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(bar)
        root.addView(outScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.3f))
        setContentView(root)
    }
}
