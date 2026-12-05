package com.kdm.wear

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject

data class WMsg(val sender: String, val body: String, val ts: Long, val mine: Boolean)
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

    val dataListener = DataClient.OnDataChangedListener { events ->
        for (e in events) {
            if (e.type == DataEvent.TYPE_CHANGED && e.dataItem.uri.path == "/state") {
                val json = DataMapItem.fromDataItem(e.dataItem).dataMap.getString("json")
                if (json != null) parse(json)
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
                            m.getBoolean("m")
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
                    if (item.uri.path == "/state") {
                        val json = DataMapItem.fromDataItem(item).dataMap.getString("json")
                        if (json != null) parse(json)
                    }
                }
            } finally {
                buf.release()
            }
        }
    }

    fun requestSync(ctx: Context) {
        Wearable.getNodeClient(ctx).connectedNodes
            .addOnSuccessListener { nodes ->
                if (nodes.isEmpty()) {
                    status = "Telefon bağlı değil"
                } else {
                    nodes.forEach { n ->
                        Wearable.getMessageClient(ctx).sendMessage(n.id, "/sync", ByteArray(0))
                    }
                }
            }
            .addOnFailureListener { status = "Bağlantı hatası" }
    }

    fun sendReply(ctx: Context, thread: String, text: String) {
        val payload = JSONObject()
            .put("thread", thread)
            .put("text", text)
            .toString()
            .toByteArray()
        Wearable.getNodeClient(ctx).connectedNodes
            .addOnSuccessListener { nodes ->
                if (nodes.isEmpty()) {
                    status = "Telefon bağlı değil"
                } else {
                    status = "Gönderiliyor…"
                    nodes.forEach { n ->
                        Wearable.getMessageClient(ctx).sendMessage(n.id, "/reply", payload)
                    }
                }
            }
            .addOnFailureListener { status = "Bağlantı hatası" }
    }
}
