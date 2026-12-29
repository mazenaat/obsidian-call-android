package com.obsidian.call

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.filled.Search
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent { ObsidianNativeApp() }
    }
}

@Composable
private fun ObsidianNativeApp() {
    val context = LocalContext.current
    var contacts by remember { mutableStateOf(emptyList<PhoneContact>()) }
    var recents by remember { mutableStateOf(emptyList<RecentCall>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var settingsOpen by remember { mutableStateOf(false) }
    val preferences = remember(context) { context.getSharedPreferences("obsidian_call_settings", Context.MODE_PRIVATE) }
    var themeMode by remember {
        mutableStateOf(runCatching { ThemeMode.valueOf(preferences.getString("theme_mode", "System") ?: "System") }.getOrDefault(ThemeMode.System))
    }
    val isDark = when (themeMode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Light -> false; ThemeMode.Dark -> true }
    var blockedNumbers by remember { mutableStateOf(preferences.getStringSet("blocked_numbers", emptySet())?.toSet() ?: emptySet()) }
    var spamNumbers by remember { mutableStateOf(preferences.getStringSet("spam_numbers", emptySet())?.toSet() ?: emptySet()) }
    var hapticsEnabled by remember { mutableStateOf(preferences.getBoolean("keypad_haptics", true)) }
    var showCallCounts by remember { mutableStateOf(preferences.getBoolean("show_call_counts", true)) }
    val view = LocalView.current
    val activity = remember(context) {
        var current: Context? = context
        while (current != null && current !is Activity) current = (current as? ContextWrapper)?.baseContext
        current as? Activity
    }
    SideEffect {
        activity?.window?.let { window ->
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    LaunchedEffect(refresh) {
        if (hasPermission(context, Manifest.permission.READ_CONTACTS)) contacts = readContacts(context)
        if (hasPermission(context, Manifest.permission.READ_CALL_LOG)) recents = readRecents(context)
    }

    MaterialTheme(colorScheme = if (isDark) darkColorScheme() else lightColorScheme()) {
        CompositionLocalProvider(LocalObsidianDark provides isDark) {
            val askPermissions = { permissions.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE)) }
            if (settingsOpen) SettingsSheet(
                onClose = { settingsOpen = false },
                themeMode = themeMode,
                onThemeModeChange = { mode -> themeMode = mode; preferences.edit().putString("theme_mode", mode.name).apply() },
                blockedNumbers = blockedNumbers,
                onUnblock = { number -> blockedNumbers = blockedNumbers - number; preferences.edit().putStringSet("blocked_numbers", blockedNumbers).apply() },
                hapticsEnabled = hapticsEnabled,
                onHapticsChange = { enabled -> hapticsEnabled = enabled; preferences.edit().putBoolean("keypad_haptics", enabled).apply() },
                showCallCounts = showCallCounts,
                onShowCallCountsChange = { enabled -> showCallCounts = enabled; preferences.edit().putBoolean("show_call_counts", enabled).apply() }
            )
            else MainShell(
                contacts, { contacts = it }, recents, { recents = it }, askPermissions, isDark,
                blockedNumbers, { number -> blockedNumbers = blockedNumbers + number; preferences.edit().putStringSet("blocked_numbers", blockedNumbers).apply() },
                { number -> blockedNumbers = blockedNumbers - number; preferences.edit().putStringSet("blocked_numbers", blockedNumbers).apply() },
                spamNumbers, { number -> spamNumbers = spamNumbers + number; preferences.edit().putStringSet("spam_numbers", spamNumbers).apply() },
                hapticsEnabled, showCallCounts
            ) { settingsOpen = true }
        }
    }
}

@Composable
private fun MainShell(
    contacts: List<PhoneContact>, onContactsChange: (List<PhoneContact>) -> Unit,
    recents: List<RecentCall>, onRecentsChange: (List<RecentCall>) -> Unit,
    askPermissions: () -> Unit, isDark: Boolean,
    blockedNumbers: Set<String>, onBlock: (String) -> Unit, onUnblock: (String) -> Unit,
    spamNumbers: Set<String>, onMarkSpam: (String) -> Unit,
    hapticsEnabled: Boolean, showCallCounts: Boolean, openSettings: () -> Unit
) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf(Screen.Dialpad) }
    var number by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var searchFocused by remember { mutableStateOf(false) }
    LaunchedEffect(searchOpen) {
        if (!searchOpen) {
            searchFocused = false
            keyboard?.hide()
        }
    }
    var historyTarget by remember { mutableStateOf<GroupedRecentCall?>(null) }
    val hazeState = remember { HazeState() }

    fun call(raw: String) {
        val n = raw.trim()
        if (n.isBlank()) return
        val action = if (hasPermission(context, Manifest.permission.CALL_PHONE)) Intent.ACTION_CALL else Intent.ACTION_DIAL
        context.startActivity(Intent(action, Uri.parse("tel:${Uri.encode(n)}")))
    }

    fun message(raw: String) {
        val n = raw.trim()
        if (n.isBlank()) return
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(n)}")))
    }

    fun copyNumber(raw: String) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("Phone", raw))
    }

    Box(Modifier.fillMaxSize()) {
        ObsidianBackdrop(hazeState, isDark)
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().height(54.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = openSettings) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "More options",
                        tint = if (isDark) Color(0xFFB8B0A5) else Color(0xFF6B655D)
                    )
                }
            }

            when (screen) {
                Screen.Dialpad -> DialpadPage(
                    number,
                    contacts,
                    recents,
                    hapticsEnabled,
                    { number += it },
                    { if (number.isNotEmpty()) number = number.dropLast(1) },
                    { call(number) },
                    hazeState,
                    "",
                    { selected -> number = selected },
                    { number = "" }
                )

                Screen.Recents -> RecentsPage(
                    recents,
                    blockedNumbers,
                    spamNumbers,
                    search,
                    { search = it },
                    hazeState,
                    ::call,
                    ::message,
                    ::copyNumber,
                    { group -> val ids = group.entries.map { it.id }.toSet(); onRecentsChange(recents.filterNot { it.id in ids }) },
                    onBlock,
                    { num -> onMarkSpam(num) },
                    { historyTarget = it },
                    onUnblock,
                    showCallCounts
                )

                Screen.Contacts -> ContactsPage(
                    contacts,
                    search,
                    { search = it },
                    hazeState,
                    askPermissions,
                    ::call,
                    ::message,
                    ::copyNumber,
                    { updated -> onContactsChange(contacts.map { if (it.id == updated.id) updated else it }) },
                    { target -> onContactsChange(contacts.filterNot { it.id == target.id }) },
                    blockedNumbers,
                    onBlock,
                    onUnblock
                )

                Screen.Search -> SearchPage(
                    search,
                    { search = it },
                    contacts,
                    recents,
                    hazeState,
                    ::call,
                    ::message
                )
            }
        }

        AnimatedVisibility(
            visible = searchOpen,
            enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                scaleIn(initialScale = .96f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)),
            exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                scaleOut(targetScale = .98f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
        ) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .then(if (searchFocused) Modifier.imePadding() else Modifier)
                    .hazeEffect(state = hazeState, style = HazeStyle(if (isDark) Color(0xFF242220).copy(alpha = .48f) else Color.White.copy(alpha = .22f), HazeTint(Color.White.copy(alpha = if (isDark) .12f else .34f)), 26.dp))
                    .fillMaxWidth().animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ).padding(horizontal = 20.dp, vertical = 8.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                color = if (isDark) Color(0xFF262320).copy(alpha = .92f) else Color.White.copy(alpha = .82f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = if (isDark) .22f else .95f)),
                shadowElevation = 8.dp
            ) {
                Row(
                    Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.weight(1f).focusRequester(searchFocus).onFocusChanged { searchFocused = it.isFocused },
                        placeholder = { Text("Search this page", color = if (isDark) Color(0xFFB8B0A5) else Color(0xFF6B655D)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Search),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = if (isDark) Color(0xFFF1ECE4) else Color(0xFF1F1D1A),
                            unfocusedTextColor = if (isDark) Color(0xFFF1ECE4) else Color(0xFF1F1D1A),
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                    IconButton(onClick = {
                        search = ""
                        searchOpen = false
                    }) { Icon(Icons.Default.Close, "Close search", tint = Color(0xFF6B655D)) }
                }
            }
        }
        if (!searchOpen) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidDock(
                    screen,
                    { screen = it; search = ""; searchOpen = false },
                    Modifier.weight(1f).graphicsLayer {
                        val scale = if (screen == Screen.Recents) .96f else 1f
                        scaleX = scale; scaleY = scale
                    },
                    hazeState,
                    {},
                    showSearch = false
                )
                if (screen == Screen.Recents || screen == Screen.Contacts) {
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.size(width = 68.dp, height = 68.dp).clip(CircleShape)
                            .hazeEffect(state = hazeState, style = HazeStyle(Color.White.copy(alpha = .18f), HazeTint(Color.White.copy(alpha = .32f)), 22.dp))
                            .background(if (isDark) Color(0xFF252321).copy(alpha = .86f) else Color.White.copy(alpha = .48f))
                            .clickable { search = ""; searchOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Search, "Search this page", tint = if (isDark) Color(0xFFF1ECE4) else Color(0xFF6B655D))
                    }
                }
            }
        }

        historyTarget?.let { group ->
            AlertDialog(
                onDismissRequest = { historyTarget = null },
                title = { Text("${group.name} (${group.count})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.entries.forEach { entry ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(entry.type, fontSize = 13.sp)
                                Text(
                                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                        .format(Date(entry.date)),
                                    fontSize = 12.sp,
                                    color = Color(0xFF6B655D)
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { historyTarget = null }) { Text("Close") }
                }
            )
        }
    }
}
