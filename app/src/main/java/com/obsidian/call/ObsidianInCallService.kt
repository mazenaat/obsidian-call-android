package com.obsidian.call

import android.os.Bundle
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.provider.ContactsContract
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext

class ObsidianInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "مكالمات OBSIDIAN", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "إشعارات المكالمات الواردة والجارية"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        currentCall = call
        showCallNotification(call)
    }

    override fun onCallRemoved(call: Call) {
        if (currentCall === call) {
            currentCall = null
            getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        }
        super.onCallRemoved(call)
    }

    private fun showCallNotification(call: Call) {
        val launch = Intent(this, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this, NOTIFICATION_ID, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val incoming = call.state == Call.STATE_RINGING
        val title = call.details.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: call.details.handle?.schemeSpecificPart.orEmpty().ifBlank { "رقم غير معروف" }
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(if (incoming) "مكالمة واردة" else "مكالمة جارية")
            .setContentText(title)
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(pending)
            .apply { if (incoming) setFullScreenIntent(pending, true) }
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "obsidian_calls"
        private const val NOTIFICATION_ID = 701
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
    val activity = LocalContext.current as? ComponentActivity
    var state by remember(call) { mutableIntStateOf(call.state) }
    var muted by remember(call) { androidx.compose.runtime.mutableStateOf(false) }
    var speaker by remember(call) { androidx.compose.runtime.mutableStateOf(false) }
    var keypadOpen by remember(call) { androidx.compose.runtime.mutableStateOf(false) }
    var seconds by remember(call) { mutableIntStateOf(0) }

    DisposableEffect(call) {
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, newState: Int) { state = newState }
        }
        call.registerCallback(callback)
        onDispose { call.unregisterCallback(callback) }
    }
    LaunchedEffect(call, state) {
        if (state == Call.STATE_ACTIVE) {
            while (true) {
                kotlinx.coroutines.delay(1000)
                seconds++
            }
        }
    }

    val number = call.details.handle?.schemeSpecificPart.orEmpty()
    val displayName = call.details.callerDisplayName?.takeIf { it.isNotBlank() } ?: number.ifBlank { "رقم غير معروف" }
    val ringing = state == Call.STATE_RINGING
    val status = when (state) {
        Call.STATE_RINGING -> "مكالمة واردة"
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "جارٍ الاتصال…"
        Call.STATE_ACTIVE -> "متصل"
        Call.STATE_HOLDING -> "قيد الانتظار"
        Call.STATE_DISCONNECTED -> "انتهت المكالمة"
        else -> "جاري تجهيز المكالمة"
    }
    val timer = "%02d:%02d".format(seconds / 60, seconds % 60)

    Column(
        Modifier.fillMaxSize()
            .background(Color(0xFF090A0E))
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("‹", Modifier.align(Alignment.Start).clickable { activity?.finish() }.padding(8.dp), color = Color.White, fontSize = 28.sp)
        Spacer(Modifier.height(54.dp))
        androidx.compose.foundation.layout.Box(
            Modifier.size(112.dp).background(
                androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF85704D), Color(0xFF27231D))),
                CircleShape
            ).border(1.dp, Color(0x73DBBE84), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(displayName.firstOrNull()?.toString() ?: "◈", color = Color(0xFFF4F2EE), fontSize = 35.sp)
        }
        Text(displayName, Modifier.padding(top = 22.dp), color = Color(0xFFF4F2EE), fontSize = 25.sp)
        Text(number, Modifier.padding(top = 6.dp), color = Color(0xFF92949D), fontSize = 12.sp)
        Text(status, Modifier.padding(top = 19.dp), color = Color(0xFFE3D0A5), fontSize = 12.sp)
        if (state == Call.STATE_ACTIVE || state == Call.STATE_HOLDING) {
            Text(timer, Modifier.padding(top = 8.dp), color = Color(0xFFB6B7BD), fontSize = 13.sp)
        }
        Spacer(Modifier.weight(1f))

        if (ringing) {
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Button(onClick = { call.reject(false, null) }) { Text("رفض") }
                Button(onClick = { call.answer(VideoProfile.STATE_AUDIO_ONLY) }) { Text("رد") }
            }
        } else {
            if (keypadOpen) {
                val keys = listOf("1","2","3","4","5","6","7","8","9","*","0","#")
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    keys.chunked(3).forEach { row ->
                        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { digit ->
                                androidx.compose.foundation.layout.Box(
                                    Modifier.size(58.dp).background(Color(0x18FFFFFF), RoundedCornerShape(18.dp))
                                        .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(18.dp))
                                        .clickable {
                                            if (digit.length == 1) {
                                                call.playDtmfTone(digit[0])
                                                Handler(Looper.getMainLooper()).postDelayed({ call.stopDtmfTone() }, 120)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) { Text(digit, color = Color.White, fontSize = 20.sp) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            val context = LocalContext.current
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxWidth().weight(0.7f),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    InCallControl("◖", if (muted) "إلغاء الكتم" else "كتم الصوت", muted) {
                        muted = !muted
                        instanceOrNull()?.setMuted(muted)
                    }
                    InCallControl("▤", if (keypadOpen) "إخفاء اللوحة" else "لوحة المفاتيح", keypadOpen) { keypadOpen = !keypadOpen }
                    InCallControl("◉", if (speaker) "إيقاف المكبر" else "مكبر الصوت", speaker) {
                        speaker = !speaker
                        instanceOrNull()?.setAudioRoute(if (speaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
                    }
                }
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    InCallControl("＋", "إضافة مكالمة", false) {
                        context.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    InCallControl("Ⅱ", if (state == Call.STATE_HOLDING) "استئناف" else "انتظار", state == Call.STATE_HOLDING) {
                        if (state == Call.STATE_HOLDING) call.unhold() else call.hold()
                    }
                    InCallControl("♙", "جهات الاتصال", false) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            androidx.compose.foundation.layout.Box(
                Modifier.size(64.dp).background(Color(0xFFBD5555), CircleShape).clickable { call.disconnect() },
                contentAlignment = Alignment.Center
            ) { Text("☎", color = Color.White, fontSize = 25.sp) }
            Text("إنهاء المكالمة", Modifier.padding(top = 8.dp, bottom = 10.dp), color = Color(0xFFF4F2EE), fontSize = 11.sp)
        }
    }
}

@Composable
private fun InCallControl(symbol: String, label: String, active: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.clickable { onClick() }
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(58.dp).background(if (active) Color(0x55C6A86B) else Color(0x19FFFFFF), CircleShape)
                .border(1.dp, Color(0x22FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) { Text(symbol, color = if (active) Color(0xFFE3D0A5) else Color(0xFFC7C8CE), fontSize = 20.sp) }
        Text(label, color = Color(0xFFA7A8AF), fontSize = 10.sp)
    }
}
