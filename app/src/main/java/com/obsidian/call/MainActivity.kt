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
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.isSystemInDarkTheme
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class PhoneDataLoad(
    val contacts: List<PhoneContact>,
    val recents: List<RecentCall>,
    val recentSections: List<RecentDaySection>,
    val dialSuggestions: List<DialSuggestion>,
    val errorMessage: String?
)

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
    var recentSections by remember { mutableStateOf(emptyList<RecentDaySection>()) }
    var dialSuggestions by remember { mutableStateOf(emptyList<DialSuggestion>()) }
    var dataLoading by remember { mutableStateOf(true) }
    var dataLoadError by remember { mutableStateOf<String?>(null) }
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
    // This effect runs once on launch and only again after an explicit permission result.
    // All provider queries and call-history grouping execute on Dispatchers.IO.
    LaunchedEffect(refresh) {
        dataLoading = true
        dataLoadError = null
        val loaded = withContext(Dispatchers.IO) {
            val errors = mutableListOf<String>()
            val loadedContacts = try {
                if (hasPermission(context, Manifest.permission.READ_CONTACTS)) readContacts(context) else emptyList()
            } catch (error: SecurityException) {
                errors += "Contacts permission was revoked."
                emptyList()
            } catch (error: Exception) {
                errors += "Contacts could not be loaded."
                emptyList()
            }
            val loadedRecents = try {
                if (hasPermission(context, Manifest.permission.READ_CALL_LOG)) readRecents(context) else emptyList()
            } catch (error: SecurityException) {
                errors += "Call-log permission was revoked."
                emptyList()
            } catch (error: Exception) {
                errors += "Call history could not be loaded."
                emptyList()
            }
            val groupedRecents = try {
                buildRecentDaySections(loadedRecents)
            } catch (error: Exception) {
                errors += "Call history could not be grouped."
                emptyList()
            }
            PhoneDataLoad(
                contacts = loadedContacts,
                recents = loadedRecents,
                recentSections = groupedRecents,
                dialSuggestions = try {
                    buildDialSuggestions(loadedContacts, loadedRecents)
                } catch (error: Exception) {
                    errors += "Dial suggestions could not be prepared."
                    emptyList()
                },
                errorMessage = errors.takeIf { it.isNotEmpty() }?.distinct()?.joinToString(" ")
            )
        }
        contacts = loaded.contacts
        recents = loaded.recents
        recentSections = loaded.recentSections
        dialSuggestions = loaded.dialSuggestions
        dataLoadError = loaded.errorMessage
        dataLoading = false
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
                contacts, { contacts = it }, recents, { recents = it }, recentSections, dialSuggestions, dataLoading, dataLoadError, askPermissions, isDark,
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
    recentSections: List<RecentDaySection>, dialSuggestions: List<DialSuggestion>,
    dataLoading: Boolean, dataLoadError: String?,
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
            if (dataLoading) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, top = 2.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    Text("Loading contacts and call history…", color = if (isDark) Color(0xFFB8B0A5) else Color(0xFF6B655D), fontSize = 11.sp)
                }
            } else if (!dataLoadError.isNullOrBlank()) {
                Text(
                    dataLoadError,
                    Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp),
                    color = Color(0xFFE35B5B),
                    fontSize = 11.sp
                )
            }

            androidx.compose.animation.AnimatedContent(
                targetState = screen,
                label = "dialer_screen_transition"
            ) { activeScreen ->
                when (activeScreen) {
                Screen.Dialpad -> DialpadPage(
                    number,
                    dialSuggestions,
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
                    recentSections,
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
        }

        // Persistent bottom host: navigation, search affordance and search field stay
        // outside the animated page content and share one inset-aware anchor.
        val showSearch = screen == Screen.Recents || screen == Screen.Contacts
        val searchProgress by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (searchOpen && showSearch) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
            label = "bottom_search_progress"
        )
        val searchAvailability by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (showSearch) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
            label = "bottom_search_availability"
        )
        val dockSurface = if (isDark) Color(0xFF252321) else Color(0xFFECE7DE)
        val activeIcon = if (isDark) Color(0xFFF1ECE4) else Color(0xFF1F1D1A)
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .height(68.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = (1f - searchProgress).coerceIn(0f, 1f)
                    scaleX = 1f - searchProgress * 0.025f
                    scaleY = 1f - searchProgress * 0.025f
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidDock(
                    active = screen,
                    onSelect = { selected ->
                        screen = selected
                        search = ""
                        searchOpen = false
                    },
                    modifier = Modifier.weight(1f),
                    hazeState = hazeState,
                    onSearch = {},
                    showSearch = false
                )
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier.size(56.dp)
                        .graphicsLayer {
                            alpha = searchAvailability * (1f - searchProgress)
                            scaleX = 0.92f + 0.08f * searchAvailability
                            scaleY = 0.92f + 0.08f * searchAvailability
                        }
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(dockSurface)
                        .clickable(enabled = showSearch && !searchOpen, indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
                            search = ""
                            searchOpen = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Search, "Search", tint = activeIcon, modifier = Modifier.size(24.dp))
                }
            }
            // Transform from the trailing edge so the search field expands horizontally
            // without changing its bottom anchor or triggering a re-layout.
            Box(
                Modifier.align(Alignment.CenterEnd).fillMaxWidth().height(56.dp)
                    .graphicsLayer {
                        alpha = searchProgress
                        scaleX = 0.08f + 0.92f * searchProgress
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                    }
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(dockSurface)
                    .border(
                        1.dp,
                        if (isDark) Color.White.copy(alpha = .12f) else Color(0xFF1F1D1A).copy(alpha = .10f),
                        androidx.compose.foundation.shape.CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    Modifier.fillMaxSize().padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, "Search", tint = activeIcon, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = if (isDark) Color(0xFFF1ECE4) else Color(0xFF1F1D1A),
                            fontSize = 15.sp
                        ),
                        modifier = Modifier.weight(1f).graphicsLayer {
                            alpha = ((searchProgress - .12f) / .88f).coerceIn(0f, 1f)
                        },
                        enabled = searchOpen,
                        decorationBox = { inner ->
                            if (search.isEmpty()) Text(
                                if (screen == Screen.Recents) "Search call history..." else "Search contacts...",
                                color = if (isDark) Color(0xFFB8B0A5) else Color(0xFF6B655D),
                                maxLines = 1
                            )
                            inner()
                        }
                    )
                    Box(
                        Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable(
                                enabled = searchOpen,
                                indication = null,
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            ) {
                                keyboard?.hide()
                                search = ""
                                searchOpen = false
                            },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.Close, "Close search", tint = activeIcon) }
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
