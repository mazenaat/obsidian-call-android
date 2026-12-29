package com.obsidian.call

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    LaunchedEffect(refresh) {
        if (hasPermission(context, Manifest.permission.READ_CONTACTS)) contacts = readContacts(context)
        if (hasPermission(context, Manifest.permission.READ_CALL_LOG)) recents = readRecents(context)
    }

    MaterialTheme(colorScheme = lightColorScheme()) {
        val askPermissions = {
            permissions.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE))
        }
        if (settingsOpen) SettingsSheet { settingsOpen = false }
        else MainShell(contacts, { contacts = it }, recents, { recents = it }, askPermissions) { settingsOpen = true }
    }
}

@Composable
private fun MainShell(
    contacts: List<PhoneContact>, onContactsChange: (List<PhoneContact>) -> Unit,
    recents: List<RecentCall>, onRecentsChange: (List<RecentCall>) -> Unit,
    askPermissions: () -> Unit, openSettings: () -> Unit
) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf(Screen.Dialpad) }
    var number by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var blockedNumbers by remember { mutableStateOf(setOf<String>()) }
    var spamNumbers by remember { mutableStateOf(setOf<String>()) }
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

    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        ObsidianBackdrop(hazeState)
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().height(54.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "OBSIDIAN",
                    color = Color(0xFF4A4640),
                    fontSize = 15.sp,
                    letterSpacing = 2.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    Icons.Default.Settings,
                    "Settings",
                    tint = Color(0xFF6B655D),
                    modifier = Modifier.clickable { openSettings() }
                )
            }

            when (screen) {
                Screen.Dialpad -> DialpadPage(
                    number,
                    contacts,
                    { number += it },
                    { if (number.isNotEmpty()) number = number.dropLast(1) },
                    { call(number) },
                    hazeState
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
                    { group -> onRecentsChange(recents.filterNot { it.number == group.number }) },
                    { num -> blockedNumbers = blockedNumbers + num },
                    { num -> spamNumbers = spamNumbers + num },
                    { historyTarget = it }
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
                    { num -> blockedNumbers = blockedNumbers + num }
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

        LiquidDock(
            screen,
            { screen = it },
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            hazeState
        )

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
