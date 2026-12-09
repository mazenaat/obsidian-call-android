package com.obsidian.call

import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class ObsidianInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        currentCall = call
        val intent = android.content.Intent(this, InCallActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        if (currentCall === call) currentCall = null
        super.onCallRemoved(call)
    }

    companion object {
        @Volatile var currentCall: Call? = null
        @Volatile var instance: ObsidianInCallService? = null
    }
}

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val call = ObsidianInCallService.currentCall
                if (call == null) {
                    Column(Modifier.fillMaxSize().background(Color(0xFF090A0D)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("لا توجد مكالمة نشطة", color = Color.White)
                    }
                } else {
                    InCallScreen(call)
                }
            }
        }
    }
}

private fun instanceOrNull(): ObsidianInCallService? = ObsidianInCallService.instance

@Composable
private fun InCallScreen(call: Call) {
    var state by remember(call) { mutableIntStateOf(call.state) }
    var muted by remember(call) { androidx.compose.runtime.mutableStateOf(false) }
    var speaker by remember(call) { androidx.compose.runtime.mutableStateOf(false) }
    DisposableEffect(call) {
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, newState: Int) {
                state = newState
            }
        }
        call.registerCallback(callback)
        onDispose { call.unregisterCallback(callback) }
    }
    val number = call.details.handle?.schemeSpecificPart.orEmpty()
    val ringing = state == Call.STATE_RINGING
    Column(
        Modifier.fillMaxSize().background(Color(0xFF090A0D)).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(if (ringing) "مكالمة واردة" else "مكالمة جارية", color = Color(0xFFE3D0A5), fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        Text(number.ifBlank { "رقم غير معروف" }, color = Color.White, fontSize = 24.sp)
        Spacer(Modifier.height(48.dp))
        if (ringing) {
            Button(onClick = { call.answer(VideoProfile.STATE_AUDIO_ONLY) }) { Text("رد") }
            Spacer(Modifier.height(14.dp))
            Button(onClick = { call.reject(false, null) }) { Text("رفض") }
        } else {
            Button(onClick = { muted = !muted; instanceOrNull()?.setMuted(muted) }) { Text(if (muted) "إلغاء كتم الصوت" else "كتم الصوت") }
            Spacer(Modifier.height(10.dp))
            Button(onClick = {
                speaker = !speaker
                instanceOrNull()?.setAudioRoute(if (speaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
            }) { Text(if (speaker) "إيقاف مكبر الصوت" else "مكبر الصوت") }
            Spacer(Modifier.height(10.dp))
            Button(onClick = { if (state == Call.STATE_HOLDING) call.unhold() else call.hold() }) { Text(if (state == Call.STATE_HOLDING) "استئناف" else "انتظار") }
            Spacer(Modifier.height(18.dp))
            Button(onClick = { call.disconnect() }) { Text("إنهاء المكالمة") }
        }
    }
}
