package com.kdm.diag

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var container: FrameLayout
    private var openThread: String? = null
    private var openName = ""
    private var draft = ""
    private val fmt = SimpleDateFormat("d MMM HH:mm", Locale("tr"))

    private fun px(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun time(ts: Long) = fmt.format(Date(ts))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        container = FrameLayout(this)
        setContentView(container)
    }

    override fun onResume() {
        super.onResume()
        Store.get(this).purge()
        DmListener.onChange = { runOnUiThread { render() } }
        render()
    }

    override fun onPause() {
        super.onPause()
        DmListener.onChange = null
    }

    override fun onBackPressed() {
        if (openThread != null) {
            openThread = null
            draft = ""
            render()
        } else {
            super.onBackPressed()
        }
    }

    private fun render() {
        container.removeAllViews()
        val t = openThread
        container.addView(if (t == null) listScreen() else chatScreen(t))
    }

    private fun listScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(48), px(16), px(8))
        }
        root.addView(TextView(this).apply {
            text = "K-DM"
            textSize = 24f
        })

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(Button(this).apply {
            text = "Bildirim erişimi"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        })
        bar.addView(Button(this).apply {
            text = "Geçmişi sil"
            setOnClickListener {
                Store.get(this@MainActivity).clear()
                render()
            }
        })
        root.addView(bar)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val chats = Store.get(this).chats()
        if (chats.isEmpty()) {
            col.addView(TextView(this).apply {
                text = "Henüz mesaj yok. Bildirim erişimi açıkken Instagram DM gelince burada görünür. Mesajlar 2 gün saklanır."
                setPadding(0, px(16), 0, 0)
            })
        }
        chats.forEach { c ->
            col.addView(TextView(this).apply {
                text = "${c.name}\n${c.last}\n${time(c.ts)}"
                textSize = 15f
                setPadding(0, px(12), 0, px(12))
                setOnClickListener {
                    openThread = c.thread
                    openName = c.name
                    render()
                }
            })
            col.addView(
                View(this).apply {
                    setBackgroundColor(Color.GRAY)
                    alpha = 0.3f
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
            )
        }
        root.addView(
            ScrollView(this).apply { addView(col) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        return root
    }

    private fun chatScreen(thread: String): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(48), px(16), px(8))
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(Button(this).apply {
            text = "←"
            setOnClickListener {
                openThread = null
                draft = ""
                render()
            }
        })
        head.addView(TextView(this).apply {
            text = openName
            textSize = 20f
        })
        root.addView(head)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        Store.get(this).messages(thread).forEach { m ->
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (m.mine) Gravity.END else Gravity.START
                topMargin = px(8)
            }
            col.addView(TextView(this).apply {
                text = (if (m.mine) "" else "${m.sender}: ") + m.body + "\n" + time(m.ts)
                textSize = 15f
                setPadding(px(12), px(8), px(12), px(8))
                setBackgroundColor(if (m.mine) 0x553F51B5 else 0x33888888)
            }, lp)
        }
        val sv = ScrollView(this).apply {
            addView(col)
            post { fullScroll(View.FOCUS_DOWN) }
        }
        root.addView(
            sv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val input = EditText(this).apply {
            hint = "Mesaj"
            setText(draft)
            setSelection(text.length)
            doAfterTextChanged { draft = it?.toString() ?: "" }
        }
        row.addView(
            input,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        row.addView(Button(this).apply {
            text = "Gönder"
            setOnClickListener {
                val msg = input.text.toString().trim()
                if (msg.isEmpty()) return@setOnClickListener
                val err = DmListener.sendReply(this@MainActivity, thread, msg)
                if (err == null) {
                    Store.get(this@MainActivity)
                        .add(thread, openName, "Ben", msg, System.currentTimeMillis(), true)
                    draft = ""
                    render()
                } else {
                    Toast.makeText(this@MainActivity, err, Toast.LENGTH_LONG).show()
                }
            }
        })
        root.addView(row)
        return root
    }
}
