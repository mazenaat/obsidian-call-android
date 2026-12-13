package com.obsidian.call

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat

private val Obsidian = Color(0xFF151412)
private val KeyFill = Color(0xFF242321)
private val KeyStroke = Color(0xFF34322F)
private val MainText = Color(0xFFE2E0DC)
private val MutedText = Color(0xFFAAA7A1)
private val CallGreen = Color(0xFF55C477)

class MainActivity : ComponentActivity() {
    private val dialerRoleRequest = registerForActivityResult(StartActivityForResult()) { }
    private var pendingNumber: String = ""
    private val callPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingNumber.isNotBlank()) placeCall(pendingNumber)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = android.graphics.Color.rgb(21, 20, 18)
        window.navigationBarColor = android.graphics.Color.rgb(21, 20, 18)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        requestDefaultDialerRoleIfNeeded()
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Obsidian) {
                    ObsidianDialer(
                        onCall = { number ->
                            pendingNumber = number
                            if (ContextCompat.checkSelfPermission(
                                    this, Manifest.permission.CALL_PHONE
                                ) == PackageManager.PERMISSION_GRANTED
                            ) placeCall(number)
                            else callPermission.launch(Manifest.permission.CALL_PHONE)
                        }
                    )
                }
            }
        }
    }

    private fun requestDefaultDialerRoleIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null && !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
                dialerRoleRequest.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
            }
        }
    }

    private fun placeCall(number: String) {
        if (number.isBlank()) return
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            == PackageManager.PERMISSION_GRANTED
        ) startActivity(intent)
    }
}

@Composable
private fun ObsidianDialer(onCall: (String) -> Unit) {
    var number by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val keys = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to "")
    )

    BoxWithConstraints(Modifier.fillMaxSize().background(Obsidian)) {
        val compact = maxHeight < 760.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            // The generous empty upper area is intentional and mirrors the supplied reference.
            Spacer(Modifier.weight(if (compact) 0.72f else 1.0f))
            Box(
                Modifier.fillMaxWidth().height(30.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(number, color = MainText, fontSize = 23.sp, letterSpacing = 2.sp)
                if (number.isNotEmpty()) {
                    Box(Modifier.align(Alignment.CenterEnd).size(34.dp).clickable {
                        number = number.dropLast(1)
                    }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Backspace, null, tint = MutedText)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            keys.forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    row.forEach { (digit, letters) ->
                        DialKey(
                            digit = digit,
                            letters = letters,
                            diameter = if (compact) 104.dp else 112.dp,
                            onClick = { number += digit }
                        )
                    }
                }
                Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(if (compact) 96.dp else 112.dp)
                        .clip(CircleShape)
                        .background(CallGreen)
                        .clickable { onCall(number) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Call", color = Color(0xFF07140B), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().height(88.dp)
                    .clip(RoundedCornerShape(48.dp))
                    .background(Color(0xFF191816))
                    .border(1.dp, Color(0xFF34322F), RoundedCornerShape(48.dp))
                    .padding(5.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tabs = listOf(
                    Icons.Default.Dialpad to "Dialpad",
                    Icons.Default.AccessTime to "Recents",
                    Icons.Default.Contacts to "Contacts",
                    Icons.Default.Search to "Search"
                )
                tabs.forEachIndexed { index, pair ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .clip(RoundedCornerShape(38.dp))
                            .background(if (selectedTab == index) Color(0xFF35332F) else Color.Transparent)
                            .border(
                                if (selectedTab == index) 1.dp else 0.dp,
                                if (selectedTab == index) Color(0xFF77736B) else Color.Transparent,
                                RoundedCornerShape(38.dp)
                            )
                            .clickable { selectedTab = index },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(pair.first, contentDescription = pair.second, tint = MainText, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.height(5.dp))
                        Text(pair.second, color = MainText, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun DialKey(
    digit: String,
    letters: String,
    diameter: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(diameter).clip(CircleShape)
            .background(KeyFill)
            .border(1.dp, KeyStroke, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(digit, color = MainText, fontSize = 30.sp, fontWeight = FontWeight.Light)
            if (letters.isNotEmpty()) {
                Text(letters, color = MutedText, fontSize = 9.sp, letterSpacing = 1.4.sp)
            }
        }
    }
}
