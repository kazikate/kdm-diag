package com.kdm.diag

import android.content.Context
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import org.json.JSONArray
import org.json.JSONObject

object WatchSync {

    fun key(thread: String): String = thread.filter { it.isLetterOrDigit() }.take(64)

    private fun build(store: Store, perChat: Int): String {
        val arr = JSONArray()
        for (c in store.chats().take(20)) {
            val ms = JSONArray()
            for (m in store.messages(c.thread).takeLast(perChat)) {
                ms.put(
                    JSONObject()
                        .put("s", m.sender)
                        .put("b", m.body)
                        .put("ts", m.ts)
                        .put("m", m.mine)
                        .put("k", m.liked)
                )
            }
            arr.put(
                JSONObject()
                    .put("t", c.thread)
                    .put("n", c.name)
                    .put("l", c.last)
                    .put("ts", c.ts)
                    .put("msgs", ms)
            )
        }
        return arr.toString()
    }

    fun push(ctx: Context) {
        try {
            val store = Store.get(ctx)
            val client = Wearable.getDataClient(ctx.applicationContext)

            var json = build(store, 20)
            if (json.length > 40000) json = build(store, 6)
            val req = PutDataMapRequest.create("/state")
            req.dataMap.putString("json", json)
            req.dataMap.putLong("stamp", System.currentTimeMillis())
            client.putDataItem(req.asPutDataRequest().setUrgent())

            for (c in store.chats().take(20)) {
                val bytes = store.avatar(c.thread) ?: continue
                val r = PutDataMapRequest.create("/avatar/" + key(c.thread))
                r.dataMap.putAsset("img", Asset.createFromBytes(bytes))
                client.putDataItem(r.asPutDataRequest())
            }
        } catch (e: Exception) {
            // saat bağlı değilse sessizce geç
        }
    }
}
