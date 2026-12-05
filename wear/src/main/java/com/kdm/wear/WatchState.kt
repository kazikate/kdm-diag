package com.kdm.wear

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject

data class WMsg(
    val sender: String,
    val body: String,
    val ts: Long,
    val mine: Boolean,
    val liked: Boolean
)

data class WChat(
    val thread: String,
    val name: String,
    val last: String,
    val ts: Long,
    val msgs: List<WMsg>
)

object WatchState {
    var chats by mutableStateOf<List<WChat>>(emptyList())
    var openThread by mutableStateOf<String?>(null)
    var status by mutableStateOf("")
    val avatars = mutableStateMapOf<String, ImageBitmap>()
    var appCtx: Context? = null

    fun key(thread: String): String = thread.filter { it.isLetterOrDigit() }.take(64)

    val dataListener = DataClient.OnDataChangedListener { events ->
        for (e in events) {
            if (e.type != DataEvent.TYPE_CHANGED) continue
            val path = e.dataItem.uri.path ?: continue
            val map = DataMapItem.fromDataItem(e.dataItem).dataMap
            if (path == "/state") {
                val json = map.getString("json")
                if (json != null) parse(json)
            } else if (path.startsWith("/avatar/")) {
                val asset = map.getAsset("img")
                val c = appCtx
                if (asset != null && c != null) loadAvatar(c, path, asset)
            }
        }
    }

    private fun loadAvatar(ctx: Context, path: String, asset: Asset) {
        val k = path.removePrefix("/avatar/")
        Wearable.getDataClient(ctx).getFdForAsset(asset).addOnSuccessListener { r ->
            try {
                val bmp = BitmapFactory.decodeStream(r.inputStream)
                if (bmp != null) avatars[k] = bmp.asImageBitmap()
            } catch (e: Exception) {
                // baş harf kalır
            }
        }
    }

    fun parse(json: String) {
        try {
            val arr = JSONArray(json)
            val out = ArrayList<WChat>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val ms = o.getJSONArray("msgs")
                val list = ArrayList<WMsg>()
                for (j in 0 until ms.length()) {
                    val m = ms.getJSONObject(j)
                    list.add(
                        WMsg(
                            m.getString("s"),
                            m.getString("b"),
                            m.getLong("ts"),
                            m.getBoolean("m"),
                            m.optBoolean("k", false)
                        )
                    )
                }
                out.add(
                    WChat(
                        o.getString("t"),
                        o.getString("n"),
                        o.getString("l"),
                        o.getLong("ts"),
                        list
                    )
                )
            }
            chats = out
        } catch (e: Exception) {
            status = "Veri okunamadı"
        }
    }

    fun loadExisting(ctx: Context) {
        Wearable.getDataClient(ctx).dataItems.addOnSuccessListener { buf ->
            try {
                for (item in buf) {
                    val path = item.uri.path ?: continue
                    val map = DataMapItem.fromDataItem(item).dataMap
                    if (path == "/state") {
                        val json = map.getString("json")
                        if (json != null) parse(json)
                    } else if (path.startsWith("/avatar/")) {
                        val asset = map.getAsset("img")
                        if (asset != null) loadAvatar(ctx, path, asset)
                    }
                }
            } finally {
                buf.release()
            }
        }
    }

    private fun send(ctx: Context, path: String, payload: ByteArray, busy: String?) {
        Wearable.getNodeClient(ctx).connectedNodes
            .addOnSuccessListener { nodes ->
                if (nodes.isEmpty()) {
                    status = "Telefon bağlı değil"
                } else {
                    if (busy != null) status = busy
                    nodes.forEach { n ->
                        Wearable.getMessageClient(ctx).sendMessage(n.id, path, payload)
                    }
                }
            }
            .addOnFailureListener { status = "Bağlantı hatası" }
    }

    fun requestSync(ctx: Context) = send(ctx, "/sync", ByteArray(0), null)

    fun sendReply(ctx: Context, thread: String, text: String) {
        val payload = JSONObject()
            .put("thread", thread)
            .put("text", text)
            .toString()
            .toByteArray()
        send(ctx, "/reply", payload, "Gönderiliyor…")
    }

    fun sendLike(ctx: Context, thread: String) =
        send(ctx, "/like", thread.toByteArray(), null)
}
