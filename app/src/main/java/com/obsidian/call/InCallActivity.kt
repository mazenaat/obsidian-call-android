package com.obsidian.call

import android.os.Bundle
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize().background(Color(0xFF151412)), color = Color(0xFF151412)) {
                    val call = remember(ActiveCall.revision.intValue) { ActiveCall.current }
                    var state by remember(call) { mutableIntStateOf(call?.state ?: Call.STATE_DISCONNECTED) }
                    var muted by remember(call) { mutableStateOf(false) }
                    var speaker by remember(call) { mutableStateOf(false) }
                    var showKeypad by remember(call) { mutableStateOf(false) }
                    DisposableEffect(call) {
                        val callback = object : Call.Callback() {
                            override fun onStateChanged(call: Call, newState: Int) { state = newState }
                        }
                        call?.registerCallback(callback)
                        onDispose { call?.unregisterCallback(callback) }
                    }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("OBSIDIAN CALL", color = Color(0xFFD4AF37), fontSize = 14.sp)
                        Spacer(Modifier.height(28.dp))
                        Text(call?.details?.handle?.schemeSpecificPart ?: "Unknown number",
                            color = Color.White, fontSize = 25.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            when (state) {
                                Call.STATE_RINGING -> "Incoming call"
                                Call.STATE_DIALING -> "Calling…"
                                Call.STATE_CONNECTING -> "Connecting…"
                                Call.STATE_NEW -> "Preparing call…"
                                Call.STATE_SELECT_PHONE_ACCOUNT -> "Selecting SIM…"
                                Call.STATE_DISCONNECTING -> "Ending call…"
                                Call.STATE_ACTIVE -> "Connected"
                                Call.STATE_HOLDING -> "On hold"
                                else -> "Call ended"
                            }, color = Color.LightGray
                        )
                        Spacer(Modifier.height(40.dp))
                        if (state == Call.STATE_RINGING) {
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Button(onClick = { ActiveCall.current?.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY) }) {
                                    Text("Answer")
                                }
                                Button(onClick = { ActiveCall.current?.reject(false, null) }) {
                                    Text("Decline")
                                }
                            }
                        } else if (state == Call.STATE_ACTIVE || state == Call.STATE_HOLDING) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = {
                                    muted = !muted
                                    ActiveCall.service?.setMuted(muted)
                                }) { Text(if (muted) "Unmute" else "Mute") }
                                Button(onClick = {
                                    speaker = !speaker
                                    ActiveCall.service?.setAudioRoute(
                                        if (speaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
                                    )
                                }) { Text(if (speaker) "Earpiece" else "Speaker") }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = {
                                    val active = ActiveCall.current
                                    if (active?.state == Call.STATE_ACTIVE) active.hold() else active?.unhold()
                                }) { Text(if (state == Call.STATE_HOLDING) "Resume" else "Hold") }
                                Button(onClick = { ActiveCall.current?.disconnect() }) { Text("End call") }
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = {
                                startActivity(Intent(this@InCallActivity, MainActivity::class.java).apply {
                                    action = Intent.ACTION_DIAL
                                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                })
                            }) { Text("Add call") }
                            val conferenceable = ActiveCall.current?.conferenceableCalls.orEmpty()
                            if (conferenceable.isNotEmpty()) {
                                Button(onClick = { ActiveCall.current?.conference(conferenceable.first()) }) {
                                    Text("Merge calls")
                                }
                            }
                            if (ActiveCall.calls.size > 1) {
                                Button(onClick = { ActiveCall.switchCall() }) { Text("Switch call") }
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { showKeypad = !showKeypad }) {
                                Text(if (showKeypad) "Hide keypad" else "Keypad / DTMF")
                            }
                            if (showKeypad) {
                                val keypad = listOf(
                                    listOf("1", "2", "3"),
                                    listOf("4", "5", "6"),
                                    listOf("7", "8", "9"),
                                    listOf("*", "0", "#")
                                )
                                keypad.forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                        row.forEach { key ->
                                            Button(
                                                modifier = Modifier.padding(4.dp).weight(1f),
                                                onClick = {
                                                    val active = ActiveCall.current
                                                    if (active != null && key.length == 1) {
                                                        active.playDtmfTone(key[0])
                                                        Handler(Looper.getMainLooper()).postDelayed(
                                                            { active.stopDtmfTone() }, 140
                                                        )
                                                    }
                                                }
                                            ) { Text(key) }
                                        }
                                    }
                                }
                            }
                        } else {
                            Button(onClick = { finish() }) { Text("Close") }
                        }
                    }
                }
            }
        }
    }
}
