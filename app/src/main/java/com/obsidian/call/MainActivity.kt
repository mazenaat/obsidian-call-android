package com.obsidian.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.util.Date

private data class PhoneContact(val name: String, val number: String, val vip: Boolean = false)
private data class RecentCall(val name: String, val number: String, val type: String, val date: Long)
private enum class Screen { Dialpad, Recents, Contacts, Search }

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent { ObsidianNativeApp() }
    }
}

@Composable
private fun ObsidianNativeApp() {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) darkColorScheme() else lightColorScheme()
    var contacts by remember { mutableStateOf(emptyList<PhoneContact>()) }
    var recents by remember { mutableStateOf(emptyList<RecentCall>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var settingsOpen by remember { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    LaunchedEffect(refresh) {
        if (has(context, Manifest.permission.READ_CONTACTS)) contacts = readContacts(context)
        if (has(context, Manifest.permission.READ_CALL_LOG)) recents = readRecents(context)
    }
    MaterialTheme(colorScheme = scheme) {
        val ask = { permissions.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE)) }
        if (settingsOpen) SettingsSheet({ settingsOpen = false }, scheme)
        else MainShell(contacts, recents, ask, scheme, { settingsOpen = true })
    }
}

@Composable
private fun MainShell(
    contacts: List<PhoneContact>,
    recents: List<RecentCall>,
    ask: () -> Unit,
    scheme: ColorScheme,
    openSettings: () -> Unit
) {
    var screen by remember { mutableStateOf(Screen.Dialpad) }
    var number by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    val context = LocalContext.current
    fun call(raw: String) {
        val n = raw.trim()
        if (n.isBlank()) return
        val action = if (has(context, Manifest.permission.CALL_PHONE)) Intent.ACTION_CALL else Intent.ACTION_DIAL
        context.startActivity(Intent(action, Uri.parse("tel:${Uri.encode(n)}")))
    }
    val hazeState = remember { HazeState() }
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.fillMaxSize().hazeSource(state = hazeState).background(Color(0xFFF6F2EA))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55E6B89C), Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.43f),
                    radius = size.width * 0.78f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55E9D3B4), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.62f),
                    radius = size.width * 0.72f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x44BFD8D5), Color.Transparent),
                    center = Offset(size.width * 0.76f, size.height * 0.82f),
                    radius = size.width * 0.58f
                )
            )
        }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
            Row(
                Modifier.fillMaxWidth().height(54.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("OBSIDIAN", color = Color(0xFF4A4640), fontSize = 15.sp, letterSpacing = 2.5.sp, fontWeight = FontWeight.Medium)
                IconButton(onClick = openSettings) { Icon(Icons.Default.Settings, "Settings", tint = Color(0xFF6B655D)) }
            }
            when (screen) {
                Screen.Dialpad -> Dialpad(number, contacts, { number += it }, { if (number.isNotEmpty()) number = number.dropLast(1) }, { call(number) }, scheme, hazeState)
                Screen.Recents -> ListPage("Recents", "Search recent calls", recents.filter { search.isBlank() || it.name.contains(search, true) || it.number.contains(search) }, { search = it }, { call(it.number) }, scheme)
                Screen.Contacts -> ContactsPage(contacts, search, { search = it }, ::call, ask, scheme)
                Screen.Search -> SearchPage(search, { search = it }, contacts, recents, ::call, scheme)
            }
        }
        LiquidDock(screen, { screen = it }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding(), scheme, hazeState)
    }
}

@Composable
private fun Dialpad(
    number: String,
    contacts: List<PhoneContact>,
    add: (String) -> Unit,
    del: () -> Unit,
    call: () -> Unit,
    c: ColorScheme,
    hazeState: HazeState
) {
    val digits = number.filter(Char::isDigit)
    val matches = if (number.isBlank()) emptyList() else contacts
        .filter { it.number.filter(Char::isDigit).contains(digits) || it.name.contains(number, true) }
        .take(3)

    Column(Modifier.fillMaxSize().padding(bottom = 104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.fillMaxWidth().weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (number.isNotEmpty()) {
                        Text(
                            text = number,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            color = Color(0xFF1E1D1A),
                            fontSize = if (number.length > 13) 25.sp else 34.sp,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.Start,
                            letterSpacing = 1.sp,
                            maxLines = 1
                        )
                    }
                }
                if (number.isNotEmpty()) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .hazeEffect(state = hazeState, style = HazeStyle(backgroundColor = Color.White.copy(alpha = .18f), tint = HazeTint(Color.White.copy(alpha = .32f)), blurRadius = 18.dp))
                            .shadow(5.dp, CircleShape)
                            .background(Color.White.copy(alpha = .48f))
                            .border(1.dp, Color.White.copy(alpha = .82f), CircleShape)
                            .clickable { del() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Backspace, "Delete digit", tint = c.onSurface, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Spacer(Modifier.size(40.dp))
                }
            }
            if (matches.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    matches.forEach { Suggestion(m = it, click = { add(it.number) }, c = c) }
                }
            }
        }

        val keys = listOf(
            "1" to "", "2" to "ABC", "3" to "DEF",
            "4" to "GHI", "5" to "JKL", "6" to "MNO",
            "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
            "*" to "", "0" to "+", "#" to ""
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            keys.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (digit, letters) ->
                        GlassKey(digit, letters, { add(digit) }, Modifier.weight(1f), c, hazeState)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.size(82.dp).clip(CircleShape)
                .hazeEffect(state = hazeState, style = HazeStyle(backgroundColor = Color(0xFF28B478).copy(alpha = .32f), tint = HazeTint(Color(0xFF28B478).copy(alpha = .40f)), blurRadius = 24.dp))
                .shadow(14.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF4CD99A), Color(0xFF16A66B))))
                .border(1.2.dp, Color.White.copy(alpha = .78f), CircleShape)
                .clickable { call() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Call, "Call", tint = Color.White, modifier = Modifier.size(29.dp))
        }
    }
}

@Composable
private fun GlassKey(n: String, letters: String, click: () -> Unit, modifier: Modifier, c: ColorScheme, hazeState: HazeState) {
    Box(modifier.height(94.dp), contentAlignment = Alignment.Center) {
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(if (pressed) .91f else 1f, label = "key-press")
        Column(
            Modifier.size(84.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape)
                .hazeEffect(state = hazeState, style = HazeStyle(backgroundColor = Color.White.copy(alpha = .16f), tint = HazeTint(Color.White.copy(alpha = .30f)), blurRadius = 26.dp))
                .shadow(if (pressed) 3.dp else 9.dp, CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = .76f), Color.White.copy(alpha = .38f))
                    )
                )
                .border(1.dp, Color.White.copy(alpha = if (pressed) .68f else .92f), CircleShape)
                .clickable(interactionSource = interaction, indication = null) { click() },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(n, fontSize = 32.sp, color = Color(0xFF1F1D1A), fontWeight = FontWeight.Medium)
            if (letters.isNotEmpty()) Text(letters, fontSize = 10.sp, color = Color(0xFF6B655D), letterSpacing = .7.sp)
        }
    }
}

@Composable
private fun Suggestion(m: PhoneContact, click: () -> Unit, c: ColorScheme) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(c.surface.copy(alpha = .48f))
            .border(1.dp, c.onSurface.copy(alpha = .10f), RoundedCornerShape(16.dp))
            .clickable { click() }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(m.name)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(m.name, fontSize = 13.sp, color = c.onSurface)
            Text(m.number, fontSize = 11.sp, color = c.onSurfaceVariant)
        }
        Icon(Icons.Default.Call, "Call contact", tint = c.onSurfaceVariant, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun LiquidDock(active: Screen, on: (Screen) -> Unit, mod: Modifier, c: ColorScheme, hazeState: HazeState) {
    val tabs = listOf(
        Screen.Dialpad to Icons.Default.Dialpad,
        Screen.Recents to Icons.Default.History,
        Screen.Contacts to Icons.Default.Contacts,
        Screen.Search to Icons.Default.Search
    )
    BoxWithConstraints(mod.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp).height(72.dp)) {
        val tabWidth = maxWidth / tabs.size
        val selectedIndex = tabs.indexOfFirst { it.first == active }.coerceAtLeast(0)
        val lensWidth = tabWidth - 10.dp
        val lensOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex + 5.dp,
            label = "dock-lens-position"
        )
        Box(
            Modifier.fillMaxSize().clip(CircleShape)
                .hazeEffect(state = hazeState, style = HazeStyle(backgroundColor = Color.White.copy(alpha = .18f), tint = HazeTint(Color.White.copy(alpha = .34f)), blurRadius = 26.dp))
                .shadow(9.dp, CircleShape)
                .background(Color.White.copy(alpha = .48f))
                .border(1.dp, Color.White.copy(alpha = .86f), CircleShape)
        )
        Box(
            Modifier.offset(x = lensOffset).width(lensWidth).fillMaxHeight().padding(vertical = 5.dp)
                .clip(CircleShape)
                .hazeEffect(state = hazeState, style = HazeStyle(backgroundColor = Color.White.copy(alpha = .20f), tint = HazeTint(Color.White.copy(alpha = .38f)), blurRadius = 18.dp))
                .shadow(7.dp, CircleShape)
                .background(Color.White.copy(alpha = .62f))
                .border(1.dp, Color.White.copy(alpha = .92f), CircleShape)
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { (screen, icon) ->
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) .82f else 1f, label = "dock-tab-press")
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(interactionSource = interaction, indication = null) { on(screen) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        screen.name,
                        tint = if (active == screen) Color(0xFF4A4640) else Color(0xFF777168),
                        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ListPage(title: String, hint: String, rows: List<RecentCall>, search: (String) -> Unit, call: (RecentCall) -> Unit, c: ColorScheme) {
    Column(Modifier.fillMaxSize().padding(bottom = 104.dp)) {
        Header(title, c)
        OutlinedTextField("", { search(it) }, Modifier.fillMaxWidth(), placeholder = { Text(hint) }, singleLine = true, shape = RoundedCornerShape(18.dp))
        LazyColumn { items(rows) { r ->
            Row(Modifier.fillMaxWidth().clickable { call(r) }.padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(r.name)
                Column(Modifier.weight(1f)) { Text(r.name, color = c.onBackground); Text("${r.number} · ${r.type}", fontSize = 12.sp, color = c.onSurfaceVariant) }
                Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(r.date)), fontSize = 11.sp, color = c.onSurfaceVariant)
            }
        } }
    }
}

@Composable
private fun ContactsPage(rows: List<PhoneContact>, q: String, search: (String) -> Unit, call: (String) -> Unit, ask: () -> Unit, c: ColorScheme) {
    Column(Modifier.fillMaxSize().padding(bottom = 104.dp)) {
        Header("Contacts", c)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, search, Modifier.weight(1f), placeholder = { Text("Search contacts") }, singleLine = true, shape = RoundedCornerShape(18.dp))
            IconButton(onClick = ask) { Icon(Icons.Default.Refresh, "Load contacts") }
        }
        LazyColumn { items(rows.filter { q.isBlank() || it.name.contains(q, true) || it.number.contains(q) }) { x ->
            Row(Modifier.fillMaxWidth().clickable { call(x.number) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(x.name)
                Column(Modifier.weight(1f)) { Text(x.name, color = c.onBackground); Text(x.number, fontSize = 12.sp, color = c.onSurfaceVariant) }
                Icon(Icons.Default.Call, "Call", tint = c.primary)
            }
        } }
    }
}

@Composable
private fun SearchPage(q: String, search: (String) -> Unit, contacts: List<PhoneContact>, recents: List<RecentCall>, call: (String) -> Unit, c: ColorScheme) {
    val results = contacts.filter { it.name.contains(q, true) || it.number.contains(q) }
    Column(Modifier.fillMaxSize().padding(bottom = 104.dp)) {
        Header("Search", c)
        OutlinedTextField(q, search, Modifier.fillMaxWidth(), placeholder = { Text("Search name or number") }, singleLine = true, shape = RoundedCornerShape(18.dp))
        LazyColumn {
            items(results) { x -> Row(Modifier.fillMaxWidth().clickable { call(x.number) }.padding(13.dp)) { Avatar(x.name); Column { Text(x.name); Text(x.number, fontSize = 12.sp) } } }
            items(recents.filter { it.name.contains(q, true) || it.number.contains(q) }) { x -> Row(Modifier.fillMaxWidth().clickable { call(x.number) }.padding(13.dp)) { Avatar(x.name); Column { Text(x.name); Text(x.number, fontSize = 12.sp) } } }
        }
    }
}

@Composable
private fun Header(title: String, c: ColorScheme) {
    Column(Modifier.padding(top = 18.dp, bottom = 18.dp)) {
        Text("OBSIDIAN CALL", fontSize = 11.sp, letterSpacing = 2.sp, color = c.primary)
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Light, color = c.onBackground)
        Text("Native Android dialer", fontSize = 12.sp, color = c.onSurfaceVariant)
    }
}

@Composable
private fun Avatar(name: String) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
        Text(name.firstOrNull()?.uppercase() ?: "?", color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun SettingsSheet(close: () -> Unit, c: ColorScheme) {
    var privateBlock by remember { mutableStateOf(true) }
    var unknown by remember { mutableStateOf(false) }
    var prefix by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().padding(24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Light, color = c.onBackground)
            TextButton(onClick = close) { Text("Done") }
        }
        Text("CALL BLOCKING & SCREENING", color = c.primary, fontSize = 11.sp, modifier = Modifier.padding(top = 25.dp))
        Setting("Block Private & Unknown ID", "Reject hidden caller IDs", privateBlock) { privateBlock = !privateBlock }
        Setting("Block Unsaved Numbers", "Allow saved contacts only", unknown) { unknown = !unknown }
        Setting("Block Prefix (+882)", "Reject selected prefixes", prefix) { prefix = !prefix }
        Text("APPEARANCE & PERFORMANCE", color = c.primary, fontSize = 11.sp, modifier = Modifier.padding(top = 25.dp))
        Text("Theme follows Android system colors automatically.", color = c.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 15.dp))
    }
}

@Composable
private fun Setting(title: String, sub: String, value: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = value, onCheckedChange = { toggle() })
    }
}

private fun has(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

private fun readContacts(c: Context): List<PhoneContact> {
    val out = mutableListOf<PhoneContact>()
    c.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
    )?.use { x ->
        while (x.moveToNext() && out.size < 500) out.add(PhoneContact(x.getString(0).orEmpty().ifBlank { "Unknown" }, x.getString(1).orEmpty()))
    }
    return out.distinctBy { it.number }
}

private fun readRecents(c: Context): List<RecentCall> {
    val out = mutableListOf<RecentCall>()
    c.contentResolver.query(
        CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
        null, null, CallLog.Calls.DATE + " DESC"
    )?.use { x ->
        while (x.moveToNext() && out.size < 200) {
            val type = when (x.getInt(2)) {
                CallLog.Calls.INCOMING_TYPE -> "Incoming"
                CallLog.Calls.MISSED_TYPE -> "Missed"
                else -> "Outgoing"
            }
            out.add(RecentCall(x.getString(0).orEmpty().ifBlank { x.getString(1) }, x.getString(1), type, x.getLong(3)))
        }
    }
    return out
}
