package com.kdm.diag

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONObject

class ReplyService : WearableListenerService() {

    override fun onMessageReceived(ev: MessageEvent) {
        when (ev.path) {
            "/sync" -> WatchSync.push(this)
            "/reply" -> handleReply(ev)
            "/like" -> handleLike(ev)
        }
    }

    private fun answer(ev: MessageEvent, result: String) {
        Wearable.getMessageClient(this)
            .sendMessage(ev.sourceNodeId, "/reply_result", result.toByteArray())
    }

    private fun handleReply(ev: MessageEvent) {
        var result = "OK"
        try {
            val o = JSONObject(String(ev.data))
            val thread = o.getString("thread")
            val text = o.getString("text")
            val err = DmListener.sendReply(this, thread, text)
            if (err == null) {
                val store = Store.get(this)
                val name = store.chats().firstOrNull { it.thread == thread }?.name ?: "Instagram"
                store.add(thread, name, "Ben", text, System.currentTimeMillis(), true)
                DmListener.onChange?.invoke()
            } else {
                result = err
            }
        } catch (e: Exception) {
            result = "HATA: ${e.message}"
        }
        answer(ev, result)
    }

    private fun handleLike(ev: MessageEvent) {
        var result = "OK"
        try {
            val thread = String(ev.data)
            val err = DmListener.sendLike(thread)
            if (err == null) {
                Store.get(this).markLastReceivedLiked(thread)
                DmListener.onChange?.invoke()
            } else {
                result = err
            }
        } catch (e: Exception) {
            result = "HATA: ${e.message}"
        }
        answer(ev, result)
    }
}
