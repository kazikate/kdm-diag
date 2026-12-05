package com.kdm.diag

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var tv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
        }
        val b1 = Button(this).apply {
            text = "Bildirim erişimini aç"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        val b2 = Button(this).apply {
            text = "Yenile"
            setOnClickListener { refresh() }
        }
        val b3 = Button(this).apply {
            text = "Test yanıtı gönder"
            setOnClickListener {
                val r = DmListener.sendReply(this@MainActivity, "test")
                Toast.makeText(this@MainActivity, r, Toast.LENGTH_LONG).show()
            }
        }
        val b4 = Button(this).apply {
            text = "Temizle"
            setOnClickListener {
                getSharedPreferences("diag", MODE_PRIVATE).edit().clear().apply()
                refresh()
            }
        }
        tv = TextView(this).apply {
            textSize = 12f
            setTextIsSelectable(true)
        }
        val sv = ScrollView(this).apply { addView(tv) }

        root.addView(b1)
        root.addView(b2)
        root.addView(b3)
        root.addView(b4)
        root.addView(
            sv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val log = getSharedPreferences("diag", MODE_PRIVATE)
            .getString("log", "Henüz Instagram bildirimi yakalanmadı.")
        tv.text = "Yanıt hedefi: ${DmListener.lastTitle ?: "yok"}\n\n$log"
    }
}
