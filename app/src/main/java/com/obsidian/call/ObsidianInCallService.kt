package com.obsidian.call

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService

class ObsidianInCallService : InCallService() {
    override fun onCreate() { super.onCreate(); ActiveCall.service = this }
    override fun onDestroy() { ActiveCall.service = null; super.onDestroy() }
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        ActiveCall.current = call
        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                ActiveCall.current = call
                val intent = Intent(this@ObsidianInCallService, InCallActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                startActivity(intent)
            }
        })
        val intent = Intent(this, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        if (ActiveCall.current === call) ActiveCall.current = null
        super.onCallRemoved(call)
    }
}

object ActiveCall {
    @Volatile var current: Call? = null
    @Volatile var service: ObsidianInCallService? = null
}
