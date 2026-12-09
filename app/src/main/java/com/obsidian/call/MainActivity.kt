package com.obsidian.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.app.role.RoleManager
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val Bg = Color(0xFF090A0D)
private val Panel = Color(0xFF17191F)
private val Line = Color(0x2BFFFFFF)
private val TextMain = Color(0xFFF4F2EE)
private val Muted = Color(0xFF92949D)
private val Gold = Color(0xFFC6A86B)
private val GoldLight = Color(0xFFE3D0A5)
private val Green = Color(0xFF72C9A0)
private val Red = Color(0xFFE87979)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ObsidianApp(intent?.data?.schemeSpecificPart.orEmpty()) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        setContent { ObsidianApp(intent.data?.schemeSpecificPart.orEmpty()) }
    }
}

private data class Contact(val name: String, val number: String, val initial: String, val favorite: Boolean = false)
private data class Recent(val name: String, val detail: String, val time: String, val missed: Boolean = false, val number: String = "")

private fun loadContacts(context: Context): List<Contact> {
    val result = mutableListOf<Contact>()
    val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.Contacts.STARRED)
    context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, projection, null, null, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC")?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val starredIndex = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)
        while (cursor.moveToNext()) {
            val name = cursor.getString(nameIndex) ?: "بدون اسم"
            val number = cursor.getString(numberIndex) ?: continue
            val favorite = starredIndex >= 0 && cursor.getInt(starredIndex) == 1
            result.add(Contact(name, number, name.firstOrNull()?.toString() ?: "؟", favorite))
        }
    }
    return result.distinctBy { it.number }
}

private fun loadRecents(context: Context): List<Recent> {
    val result = mutableListOf<Recent>()
    val projection = arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE)
    context.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, null, null, "${CallLog.Calls.DATE} DESC")?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
        val numberIndex = cursor.getColumnIndex(CallLog.Calls.NUMBER)
        val typeIndex = cursor.getColumnIndex(CallLog.Calls.TYPE)
        val dateIndex = cursor.getColumnIndex(CallLog.Calls.DATE)
        while (cursor.moveToNext()) {
            val number = cursor.getString(numberIndex) ?: ""
            val name = cursor.getString(nameIndex) ?: number
            val type = cursor.getInt(typeIndex)
            val missed = type == CallLog.Calls.MISSED_TYPE
            val detail = when (type) {
                CallLog.Calls.INCOMING_TYPE -> "مكالمة واردة"
                CallLog.Calls.OUTGOING_TYPE -> "مكالمة صادرة"
                CallLog.Calls.MISSED_TYPE -> "مكالمة فائتة"
                CallLog.Calls.REJECTED_TYPE -> "مكالمة مرفوضة"
                else -> "مكالمة"
            }
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(cursor.getLong(dateIndex)))
            result.add(Recent(name, detail, time, missed, number))
        }
    }
    return result
}

private fun placePhoneCall(context: Context, number: String) {
    val roleManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.getSystemService(RoleManager::class.java) else null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true) {
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        telecomManager.placeCall(Uri.fromParts("tel", number, null), Bundle())
    } else {
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

@Composable
private fun ObsidianApp(initialNumber: String = "") {
    var page by remember { mutableStateOf("home") }
    var digits by remember { mutableStateOf(initialNumber) }
    var toast by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf(emptyList<Contact>()) }
    var recents by remember { mutableStateOf(emptyList<Recent>()) }
    var pendingCall by remember { mutableStateOf("") }
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) contacts = loadContacts(context)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) recents = loadRecents(context)
    }
    val roleManager = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.getSystemService(RoleManager::class.java) else null
    }
    var isDefaultDialer by remember { mutableStateOf(roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefaultDialer = roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { contacts = loadContacts(context); page = "contacts" } else toast = "يلزم السماح بالوصول إلى جهات الاتصال"
    }
    val callLogPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { recents = loadRecents(context); page = "activity" } else { recents = emptyList(); toast = "لم يتم منح إذن سجل المكالمات" }
    }
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pendingCall.isNotBlank()) { try { placePhoneCall(context, pendingCall) } catch (_: Exception) { toast = "تعذر بدء المكالمة" } }
        else toast = "لم يتم منح إذن إجراء المكالمات"
    }
    fun openContacts() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) { contacts = loadContacts(context); page = "contacts" }
        else contactsPermission.launch(Manifest.permission.READ_CONTACTS)
    }
    fun openActivity() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) { recents = loadRecents(context); page = "activity" }
        else callLogPermission.launch(Manifest.permission.READ_CALL_LOG)
    }
    fun startCall(number: String) {
        pendingCall = number
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) { try { placePhoneCall(context, number) } catch (_: Exception) { toast = "تعذر بدء المكالمة" } }
        else callPermission.launch(Manifest.permission.CALL_PHONE)
    }
    fun openSearch() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            contacts = loadContacts(context)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
            recents = loadRecents(context)
        }
        page = "activity"
    }
    fun refreshHomeData() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) contacts = loadContacts(context)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) recents = loadRecents(context)
    }
    fun navigateTo(target: String) {
        when (target) {
            "contacts" -> openContacts()
            "activity" -> openSearch()
            else -> page = target
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = GoldLight, onBackground = TextMain,
        onSurface = TextMain, secondary = Green
    )) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(listOf(Color(0xFF25232A), Bg, Color(0xFF07080B)))
            )
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                StatusStrip()
                AnimatedContent(
                    targetState = page,
                    modifier = Modifier.weight(1f).pointerInput(page) {
                        var drag = 0f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { _, amount -> drag += amount },
                            onDragEnd = {
                                if (abs(drag) > 80f) {
                                    val order = listOf("home", "contacts", "privacy", "activity")
                                    val index = order.indexOf(page).coerceAtLeast(0)
                                    val next = (index + if (drag < 0f) 1 else -1).coerceIn(0, order.lastIndex)
                                    navigateTo(order[next])
                                }
                                drag = 0f
                            }
                        )
                    },
                    transitionSpec = { (slideInHorizontally { it / 9 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 9 } + fadeOut()) },
                    label = "pages"
                ) { active ->
                    when (active) {
                        "contacts" -> ContactsPage(query, { query = it }, contacts, ::startCall) {
                            val intent = Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
                            context.startActivity(intent)
                        }
                        "activity" -> ActivityPage(query, { query = it }, contacts, recents, ::startCall)
                        "privacy" -> PrivacyPage(
                            isDefaultDialer = isDefaultDialer,
                            onRequestDialer = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                                    roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                                }
                            },
                            onOpenSettings = {
                                val settingsIntent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                context.startActivity(settingsIntent)
                            }
                        )
                        else -> HomePage(
                            digits = digits,
                            contacts = contacts,
                            recents = recents,
                            onDigit = { digits += it },
                            onDelete = { if (digits.isNotEmpty()) digits = digits.dropLast(1) },
                            onCall = { if (digits.isNotBlank()) startCall(digits) else toast = "أدخل رقم الهاتف أولاً" },
                            onCallNumber = ::startCall,
                            onToast = { toast = it },
                            onSearch = { openSearch() },
                            onContacts = { openContacts() },
                            onSettings = { page = "privacy" }
                        )
                    }
                }
            }
            BottomNavigation(page, ::navigateTo, Modifier.align(Alignment.BottomCenter))
            if (toast.isNotBlank()) {
                Surface(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp),
                    shape = RoundedCornerShape(30.dp), color = Color(0xEE27282D),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Line)
                ) {
                    Text(toast, Modifier.padding(horizontal = 18.dp, vertical = 10.dp), color = TextMain, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun StatusStrip() {
    Spacer(Modifier.fillMaxWidth().height(48.dp))
}

@Composable
private fun HomePage(
    digits: String,
    contacts: List<Contact>,
    recents: List<Recent>,
    onDigit: (String) -> Unit,
    onDelete: () -> Unit,
    onCall: () -> Unit,
    onCallNumber: (String) -> Unit,
    onToast: (String) -> Unit,
    onSearch: () -> Unit,
    onContacts: () -> Unit,
    onSettings: () -> Unit
) {
    val favorites = contacts.filter { it.favorite }.take(12)
    Column(
        Modifier.fillMaxSize().padding(bottom = 92.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.Start
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 25.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Brand("CALL")
            RoundIcon(Icons.Default.Settings, onSettings)
        }
        Text("مساء الخير", color = Muted, fontSize = 11.sp)
        Text("اتصالك،\nبهدوء أكثر.", Modifier.padding(top = 5.dp, bottom = 18.dp), color = TextMain, fontSize = 27.sp, lineHeight = 37.sp, fontWeight = FontWeight.Medium)
        Row(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(17.dp))
                .background(Color(0x0EFFFFFF)).border(1.dp, Line, RoundedCornerShape(17.dp))
                .clickable { onSearch() }.padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("⌕", color = Color(0xFFC4C4C8), fontSize = 20.sp)
            Spacer(Modifier.width(10.dp))
            Text("ابحث عن جهة اتصال أو رقم", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text("⌘ K", color = Muted, fontSize = 10.sp)
        }
        SectionHeader("المفضّلة", "عرض الكل", onContacts)
        if (favorites.isEmpty()) {
            Text("جهات الاتصال المفضّلة ستظهر هنا بعد منح إذن جهات الاتصال وإضافتها للمفضّلة.", Modifier.padding(horizontal = 2.dp, vertical = 8.dp), color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                favorites.forEach { contact ->
                    ContactAvatar(contact.initial, contact.name, contact.favorite) { onCallNumber(contact.number) }
                }
            }
        }
        GlassPanel(Modifier.fillMaxWidth().padding(top = 13.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("لوحة الاتصال", color = Color(0xFFC6C6CA), fontSize = 12.sp)
                Text("SMART DIAL", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
            }
            Box(Modifier.fillMaxWidth().height(42.dp), contentAlignment = Alignment.Center) {
                Text(digits.ifBlank { " " }, color = TextMain, fontSize = 24.sp, letterSpacing = 3.sp, textAlign = TextAlign.Center, maxLines = 1)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val keys = listOf(
                    "1" to "", "2" to "ABC", "3" to "DEF",
                    "4" to "GHI", "5" to "JKL", "6" to "MNO",
                    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
                    "*" to "", "0" to "+", "#" to ""
                )
                Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    keys.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (number, letters) ->
                                Column(
                                    Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(19.dp))
                                        .background(Color(0x0BFFFFFF)).border(1.dp, Color(0x11FFFFFF), RoundedCornerShape(19.dp))
                                        .clickable { onDigit(number) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(number, color = TextMain, fontSize = 22.sp, lineHeight = 24.sp)
                                    if (letters.isNotBlank()) Text(letters, color = Color(0xFF898B94), fontSize = 8.sp, letterSpacing = 1.5.sp)
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("⌫", Modifier.clickable { onDelete() }.padding(10.dp), color = Muted, fontSize = 20.sp)
                Spacer(Modifier.width(22.dp))
                Box(
                    Modifier.size(59.dp).shadow(9.dp, CircleShape).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(GoldLight, Color(0xFFA98A51))))
                        .clickable { onCall() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Call, null, tint = Color(0xFF16140F), modifier = Modifier.size(25.dp)) }
                Spacer(Modifier.width(22.dp))
                Text("＋", Modifier.clickable { onToast("إضافة الرقم إلى جهات الاتصال") }.padding(10.dp), color = Muted, fontSize = 21.sp)
            }
        }
        SectionHeader("آخر المكالمات", "السجل الكامل") { onSearch() }
        if (recents.isEmpty()) {
            Text("ستظهر مكالماتك الأخيرة هنا بعد السماح بالوصول إلى سجل المكالمات.", Modifier.padding(horizontal = 2.dp, vertical = 8.dp), color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
        } else {
            Column(Modifier.fillMaxWidth()) {
                recents.take(5).forEach { RecentRow(it, onCallNumber) }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}
@Composable
private fun ContactsPage(query: String, onQuery: (String) -> Unit, contacts: List<Contact>, onCall: (String) -> Unit, onAdd: () -> Unit) {
    val visible = contacts.filter { query.isBlank() || it.name.contains(query, true) || it.number.contains(query) }
    val favorites = visible.filter { it.favorite }
    val others = visible.filter { !it.favorite }.groupBy { it.name.firstOrNull()?.uppercaseChar()?.toString() ?: "#" }.toSortedMap()
    Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Brand("PEOPLE")
            RoundIcon(Icons.Default.PersonAdd, onAdd)
        }
        Text("جهات الاتصال", Modifier.padding(top = 18.dp, bottom = 19.dp), color = TextMain, fontSize = 27.sp, fontWeight = FontWeight.Medium)
        SearchField(query, onQuery, "ابحث في جهات الاتصال")
        LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
            if (favorites.isNotEmpty()) {
                item { Text("المفضّلة", Modifier.padding(start = 4.dp, top = 17.dp, bottom = 6.dp), color = GoldLight, fontSize = 10.sp) }
                items(favorites) { ContactRow(it, onCall) }
            }
            others.forEach { (letter, entries) ->
                item { Text(letter, Modifier.padding(start = 4.dp, top = 13.dp, bottom = 5.dp), color = GoldLight, fontSize = 10.sp) }
                items(entries) { ContactRow(it, onCall) }
            }
            if (visible.isEmpty()) item { Text(if (contacts.isEmpty()) "لا توجد جهات اتصال أو لم يتم منح الإذن بعد." else "لا توجد نتائج مطابقة.", Modifier.padding(18.dp), color = Muted, fontSize = 12.sp) }
        }
    }
}
@Composable
private fun ActivityPage(
    query: String,
    onQuery: (String) -> Unit,
    contacts: List<Contact>,
    recents: List<Recent>,
    onCall: (String) -> Unit
) {
    val filteredContacts = contacts.filter { query.isBlank() || it.name.contains(query, true) || it.number.contains(query) }
    val filteredRecents = recents.filter { query.isBlank() || it.name.contains(query, true) || it.detail.contains(query, true) || it.number.contains(query) }
    Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
        Brand("SEARCH")
        Text("البحث", Modifier.padding(top = 12.dp, bottom = 16.dp), color = TextMain, fontSize = 27.sp)
        SearchField(query, onQuery, "ابحث عن اسم أو رقم")
        LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
            if (filteredContacts.isNotEmpty()) {
                item { SectionHeader("جهات الاتصال", "مطابقة") {} }
                items(filteredContacts) { ContactRow(it, onCall) }
            }
            item { SectionHeader("سجل المكالمات", "الأحدث") {} }
            items(filteredRecents) { RecentRow(it, onCall) }
            if (filteredContacts.isEmpty() && filteredRecents.isEmpty()) {
                item {
                    Text(
                        if (query.isBlank()) "اكتب اسماً أو رقماً للبحث." else "لا توجد نتائج مطابقة.",
                        Modifier.padding(18.dp), color = Muted, fontSize = 12.sp
                    )
                }
            }
        }
    }
}
@Composable
private fun PrivacyPage(isDefaultDialer: Boolean, onRequestDialer: () -> Unit, onOpenSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
        Brand("PRIVACY & DEVICE")
        Text("الخصوصية والإعدادات", Modifier.padding(top = 18.dp), color = TextMain, fontSize = 25.sp)
        Text("تطبيق الاتصال الافتراضي", Modifier.padding(top = 22.dp, bottom = 10.dp), color = GoldLight, fontSize = 13.sp)
        Text(if (isDefaultDialer) "OBSIDIAN CALL هو تطبيق الاتصال الافتراضي." else "لم يتم تعيين OBSIDIAN CALL كتطبيق الاتصال الافتراضي بعد.", Modifier.padding(top = 4.dp), color = if (isDefaultDialer) Green else GoldLight, fontSize = 12.sp)
        if (!isDefaultDialer) {
            Button(onClick = onRequestDialer, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text("طلب تعيينه كتطبيق الاتصال الافتراضي")
            }
        }
        Text("صلاحيات التطبيق", Modifier.padding(top = 22.dp, bottom = 10.dp), color = GoldLight, fontSize = 13.sp)
        Text("جهات الاتصال وسجل المكالمات وإجراء الاتصالات تُطلب عند استخدام كل ميزة. بياناتك لا تُرسل إلى خادم خارجي.", color = Muted, fontSize = 12.sp, lineHeight = 20.sp)
        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
            Text("إدارة أذونات التطبيق من إعدادات Android")
        }
    }
}

@Composable
private fun SearchField(value: String, onValue: (String) -> Unit, hint: String) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(17.dp))
            .background(Color(0x14FFFFFF)).border(1.dp, Line, RoundedCornerShape(17.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⌕", color = Muted, fontSize = 19.sp)
        Spacer(Modifier.width(10.dp))
        BasicTextField(value, onValue, Modifier.weight(1f), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 12.sp), decorationBox = { inner ->
            if (value.isEmpty()) Text(hint, color = Muted, fontSize = 12.sp)
            inner()
        })
    }
}

@Composable
private fun Brand(subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x2EC6A86B)).border(1.dp, Gold, RoundedCornerShape(12.dp)), Alignment.Center) {
            Text("◈", color = GoldLight)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text("OBSIDIAN", color = TextMain, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 9.sp, letterSpacing = 1.3.sp)
        }
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(39.dp).clip(CircleShape).background(Color(0x17FFFFFF)).border(1.dp, Line, CircleShape).clickable { onClick() }, Alignment.Center) {
        Icon(icon, null, tint = TextMain, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SectionHeader(title: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 22.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(action, Modifier.clickable { onClick() }.padding(4.dp), color = GoldLight, fontSize = 11.sp)
    }
}

@Composable
private fun GlassPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(RoundedCornerShape(27.dp)).background(Brush.linearGradient(listOf(Color(0x19FFFFFF), Color(0x08FFFFFF)))).border(1.dp, Line, RoundedCornerShape(27.dp)).padding(18.dp), content = content)
}

@Composable
private fun ContactAvatar(initial: String, name: String, gold: Boolean = false, onClick: (() -> Unit)? = null) {
    Column(Modifier.width(65.dp).clickable(enabled = onClick != null) { onClick?.invoke() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(54.dp).clip(CircleShape)
                .background(if (gold) Brush.linearGradient(listOf(Color(0xFF806B4A), Color(0xFF29251F))) else Brush.linearGradient(listOf(Color(0xFF41434B), Color(0xFF202127))))
                .border(1.dp, if (gold) Gold else Line, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(initial, color = TextMain, fontSize = 17.sp)
        }
        Text(name, color = Color(0xFFC8C8CD), fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun SmallAvatar(initial: String, gold: Boolean, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape)
        .background(if (gold) Brush.linearGradient(listOf(Color(0xFF806B4A), Color(0xFF29251F))) else Brush.linearGradient(listOf(Color(0xFF41434B), Color(0xFF202127))))
        .border(1.dp, if (gold) Color(0x66C6A86B) else Line, CircleShape), contentAlignment = Alignment.Center
    ) { Text(initial, color = TextMain, fontSize = (size * 0.31f).sp) }
}
@Composable
private fun ContactRow(contact: Contact, onCall: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        SmallAvatar(contact.initial, contact.favorite, 42)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(contact.name, color = TextMain, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(contact.number, color = Muted, fontSize = 10.sp)
        }
        Text("☎", Modifier.clickable { onCall(contact.number) }.padding(10.dp), color = GoldLight, fontSize = 17.sp)
    }
}
@Composable
private fun RecentRow(item: Recent, onCall: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        SmallAvatar(item.name.firstOrNull()?.toString() ?: "؟", item.name.startsWith("محمد"), 40)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, color = TextMain, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.detail, color = if (item.missed) Red else Muted, fontSize = 10.sp)
        }
        Text(item.time, color = Muted, fontSize = 10.sp)
        Text("☎", Modifier.clickable { if (item.number.isNotBlank()) onCall(item.number) }.padding(start = 12.dp, end = 4.dp), color = GoldLight, fontSize = 16.sp)
    }
}
@Composable
private fun BottomNavigation(page: String, onPage: (String) -> Unit, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)
            .height(76.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xF026282D), Color(0xEA101116))))
            .border(1.dp, Color(0x30FFFFFF), CircleShape)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val items = listOf(
            Triple("home", Icons.Default.Dialpad, "لوحة الأرقام"),
            Triple("contacts", Icons.Default.Contacts, "جهات الاتصال"),
            Triple("privacy", Icons.Default.Settings, "الإعدادات"),
            Triple("activity", Icons.Default.Search, "البحث")
        )
        items.forEach { (id, icon, label) ->
            val selected = page == id
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                    .background(if (selected) Color(0x24C6A86B) else Color.Transparent)
                    .clickable { onPage(id) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(icon, null, tint = if (selected) GoldLight else Color(0xFF858791), modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(4.dp))
                Text(label, color = if (selected) GoldLight else Color(0xFF858791), fontSize = 9.sp)
            }
        }
    }
    }
}
