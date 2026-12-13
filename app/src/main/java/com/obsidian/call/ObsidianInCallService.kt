package com.obsidian.call

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.runtime.mutableIntStateOf

class ObsidianInCallService : InCallService() {
    private val callCallbacks = ConcurrentHashMap<Call, Call.Callback>()
    override fun onCreate() { super.onCreate(); ActiveCall.service = this }
    override fun onDestroy() { ActiveCall.service = null; super.onDestroy() }
    override fun onBringToForeground(showDialpad: Boolean) {
        val intent = Intent(this, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("show_dialpad", showDialpad)
        startActivity(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        ActiveCall.add(call)
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                ActiveCall.onStateChanged(call, state)
            }
        }
        callCallbacks[call] = callback
        call.registerCallback(callback)
        val intent = Intent(this, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        callCallbacks.remove(call)?.let { call.unregisterCallback(it) }
        ActiveCall.remove(call)
        super.onCallRemoved(call)
    }
}

object ActiveCall {
    val calls = CopyOnWriteArrayList<Call>()
    val revision = mutableIntStateOf(0)
    @Volatile var current: Call? = null
    @Volatile var service: ObsidianInCallService? = null

    fun add(call: Call) {
        calls.addIfAbsent(call)
        current = call
        revision.intValue++
    }

    fun onStateChanged(call: Call, state: Int) {
        if (state == Call.STATE_ACTIVE || state == Call.STATE_RINGING || current == null) current = call
        revision.intValue++
    }

    fun remove(call: Call) {
        calls.remove(call)
        if (current === call) current = calls.lastOrNull()
        revision.intValue++
    }

    fun switchCall() {
        val next = calls.firstOrNull { it !== current } ?: return
        val previous = current
        if (previous?.state == Call.STATE_ACTIVE) previous.hold()
        current = next
        if (next.state == Call.STATE_HOLDING) next.unhold()
        revision.intValue++
    }
}
