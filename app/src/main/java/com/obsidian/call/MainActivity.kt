package com.obsidian.call

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.ContentUris
import android.provider.ContactsContract
import android.content.pm.PackageManager
import android.net.Uri
import android.telecom.PhoneAccountHandle
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private val Obsidian = Color(0xFF090A0E)
private val KeyFill = Color(0xFF202127)
private val KeyStroke = Color(0x26FFFFFF)
private val MainText = Color(0xFFF5F3EE)
private val MutedText = Color(0xFF8E8E97)
private val Gold = Color(0xFFD4B46A)
private val CallGreen = Color(0xFF59C173)

class MainActivity : ComponentActivity() {
    private var pendingNumber: String = ""
    private var pendingAccount: PhoneAccountHandle? = null
    private val permissionRevision = mutableIntStateOf(0)
    private val dialerRoleRequest = registerForActivityResult(StartActivityForResult()) {
        permissionRevision.intValue++
    }
    private val runtimePermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionRevision.intValue++ }
    private val callPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingNumber.isNotBlank()) placeCall(pendingNumber, pendingAccount)
        else if (!granted) Toast.makeText(this, "Call permission was denied.", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.rgb(21, 20, 18)
        window.navigationBarColor = android.graphics.Color.rgb(21, 20, 18)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        intent.data?.schemeSpecificPart?.let { keypadNumber = it }
        requestDefaultDialerRoleIfNeeded()
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = Obsidian) {
                    ObsidianDialer(
                        permissionRevision = permissionRevision.intValue,
                        onCall = ::requestCall,
                        onRequestDialerRole = { requestDefaultDialerRoleIfNeeded() },
                        onAddContact = { addContact() },
                        onEditContact = { editContact(it) },
                        onRequestDataPermissions = {
                            runtimePermissions.launch(arrayOf(
                                Manifest.permission.READ_CONTACTS,
                                Manifest.permission.READ_CALL_LOG,
                                Manifest.permission.WRITE_CONTACTS,
                                Manifest.permission.READ_PHONE_STATE
                            ))
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        permissionRevision.intValue++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.schemeSpecificPart?.let { incoming ->
            if (intent.action == Intent.ACTION_DIAL) {
                // A DIAL intent opens the native keypad with the supplied number.
                keypadNumber = incoming
            }
        }
    }

    private fun addContact() {
        val intent = Intent(Intent.ACTION_INSERT).setType(ContactsContract.Contacts.CONTENT_TYPE)
        startActivity(intent)
    }

    fun editContact(contactId: Long) {
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        startActivity(Intent(Intent.ACTION_EDIT, uri))
    }

    private fun requestDefaultDialerRoleIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val manager = getSystemService(RoleManager::class.java)
            if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                !manager.isRoleHeld(RoleManager.ROLE_DIALER)
            ) {
                dialerRoleRequest.launch(manager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
            }
        } else {
            val telecom = getSystemService(android.telecom.TelecomManager::class.java)
            if (telecom?.defaultDialerPackage != packageName) {
                val request = Intent(android.telecom.TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                    .putExtra(android.telecom.TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
                dialerRoleRequest.launch(request)
            }
        }
    }

    private fun requestCall(number: String, account: PhoneAccountHandle? = null) {
        if (number.isBlank()) return
        pendingNumber = number
        pendingAccount = account
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        ) placeCall(number, account) else callPermission.launch(Manifest.permission.CALL_PHONE)
    }

    private fun placeCall(number: String, account: PhoneAccountHandle? = null) {
        if (number.isBlank()) return
        val uri = Uri.fromParts("tel", number, null)
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                val telecom = getSystemService(android.telecom.TelecomManager::class.java)
                if (telecom != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    val extras = Bundle().apply { if (account != null) putParcelable(android.telecom.TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account) }
                    telecom.placeCall(uri, extras)
                } else {
                    startActivity(Intent(Intent.ACTION_CALL, uri))
                }
            } else startActivity(Intent(Intent.ACTION_CALL, uri))
        } catch (_: SecurityException) {
            Toast.makeText(this, "Unable to place call. Check default dialer and call permissions.", Toast.LENGTH_LONG).show()
        } catch (_: IllegalArgumentException) {
            Toast.makeText(this, "Invalid phone number or SIM account.", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        // Shared only to deliver an ACTION_DIAL number into the Compose screen.
        var keypadNumber by mutableStateOf("")
    }
}

@Composable
private fun ObsidianDialer(
    permissionRevision: Int,
    onCall: (String, PhoneAccountHandle?) -> Unit,
    onRequestDataPermissions: () -> Unit,
    onRequestDialerRole: () -> Unit,
    onAddContact: () -> Unit,
    onEditContact: (Long) -> Unit
) {
    val context = LocalContext.current
    var number by rememberSaveable { mutableStateOf(MainActivity.keypadNumber) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var previousTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var contacts by remember { mutableStateOf(emptyList<PhoneContact>()) }
    var recents by remember { mutableStateOf(emptyList<RecentCall>()) }
    var simAccounts by remember { mutableStateOf(emptyList<SimOption>()) }
    var showSimChooser by remember { mutableStateOf(false) }
    var pendingSimNumber by remember { mutableStateOf("") }
    val hasContactsPermission = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED
    val hasCallLogPermission = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CALL_LOG
    ) == PackageManager.PERMISSION_GRANTED
    val hasPhoneStatePermission = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_PHONE_STATE
    ) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(selectedTab, permissionRevision) {
        if (hasContactsPermission) contacts = TelephonyData.contacts(context)
        if (hasCallLogPermission) recents = TelephonyData.recentCalls(context)
        if (hasPhoneStatePermission) simAccounts = TelephonyData.phoneAccounts(context)
    }
    LaunchedEffect(MainActivity.keypadNumber) {
        if (MainActivity.keypadNumber.isNotBlank()) {
            number = MainActivity.keypadNumber
            MainActivity.keypadNumber = ""
        }
    }
    val dialSuggestions = remember(number, contacts, recents) {
        if (number.isBlank()) emptyList() else {
            val typedDigits = number.filter { it.isDigit() }
            if (typedDigits.isBlank()) emptyList() else {
                val recentAsContacts = recents.map { call ->
                    PhoneContact(-call.id, call.name.ifBlank { call.number.ifBlank { "Unknown number" } }, call.number, false)
                }
                (contacts + recentAsContacts)
                    .filter { contact ->
                        val candidate = contact.number.filter { it.isDigit() }
                        candidate.isNotBlank() && (candidate.startsWith(typedDigits) || candidate.contains(typedDigits))
                    }
                    .distinctBy { it.number.filter { digit -> digit.isDigit() } }
                    .take(5)
            }
        }
    }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = if (selectedTab == 4) previousTab else 0
    }

    Column(Modifier.fillMaxSize().background(Obsidian).padding(horizontal = 24.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> DialpadContent(
                    number = number,
                    suggestions = dialSuggestions,
                    onNumber = { number = it },
                    onSuggestionSelected = { number = it }
                ) { dialNumber ->
                    when {
                        dialNumber.isBlank() -> Unit
                        simAccounts.size > 1 -> {
                            pendingSimNumber = dialNumber
                            showSimChooser = true
                        }
                        else -> onCall(dialNumber, simAccounts.firstOrNull()?.handle)
                    }
                }
                1 -> DataListContent(
                    title = "Recent calls",
                    needsPermission = !hasCallLogPermission,
                    emptyText = "No recent calls",
                    onGrant = onRequestDataPermissions,
                    onSelect = { number = it; selectedTab = 0 },
                    rows = recents.map { call ->
                        val label = call.name.ifBlank { call.number.ifBlank { "Unknown number" } }
                        val kind = when (call.type) {
                            android.provider.CallLog.Calls.INCOMING_TYPE -> "Incoming"
                            android.provider.CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                            android.provider.CallLog.Calls.MISSED_TYPE -> "Missed"
                            android.provider.CallLog.Calls.REJECTED_TYPE -> "Rejected"
                            else -> "Call"
                        }
                        val duration = "%02d:%02d".format(call.durationSeconds / 60, call.durationSeconds % 60)
                        Triple(label, "$kind  •  $duration  •  " + DateFormat.getDateTimeInstance(
                            DateFormat.SHORT, DateFormat.SHORT
                        ).format(Date(call.dateMillis)), call.number)
                    }
                )
                2 -> ContactsContent(
                    contacts = contacts,
                    needsPermission = !hasContactsPermission,
                    onGrant = onRequestDataPermissions,
                    onSelect = { number = it; selectedTab = 0 },
                    onAddContact = onAddContact,
                    onEdit = onEditContact,
                    onFavorite = { contact ->
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            if (TelephonyData.setFavorite(context, contact.id, !contact.starred)) {
                                contacts = TelephonyData.contacts(context)
                            }
                        } else onRequestDataPermissions()
                    }
                )
                4 -> SettingsContent(
                    isDefaultDialer = context.getSystemService(android.telecom.TelecomManager::class.java)
                        ?.defaultDialerPackage == context.packageName,
                    contactsGranted = hasContactsPermission,
                    callLogGranted = hasCallLogPermission,
                    phoneStateGranted = hasPhoneStatePermission,
                    onRequestRole = onRequestDialerRole,
                    onRequestPermissions = onRequestDataPermissions,
                    onClose = { selectedTab = previousTab }
                )
                else -> {
                    Column(Modifier.fillMaxSize().padding(top = 36.dp)) {
                        Text("Search", color = Gold, fontSize = 13.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(16.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = MainText, fontSize = 18.sp),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                .background(KeyFill).padding(18.dp),
                            decorationBox = { inner ->
                                if (searchQuery.isEmpty()) Text("Name or phone number", color = MutedText)
                                inner()
                            }
                        )
                        Spacer(Modifier.height(14.dp))
                        if (!hasContactsPermission) {
                            PermissionPrompt("Contacts access is required to search your address book.", onRequestDataPermissions)
                        } else {
                            val matches = contacts.filter {
                                it.name.contains(searchQuery, true) || it.number.contains(searchQuery, true)
                            }
                            LazyColumn {
                                items(matches, key = { "${it.id}-${it.number}" }) { contact ->
                                    ContactRow(contact.name, contact.number, onClick = { number = contact.number; selectedTab = 0 })
                                }
                            }
                        }
                    }
                }
            }
            if (selectedTab != 4) {
                IconButton(
                    onClick = { previousTab = selectedTab; selectedTab = 4 },
                    modifier = Modifier.align(Alignment.TopStart).padding(top = 4.dp)
                ) {
                    Icon(Icons.Default.Menu, contentDescription = "Open settings", tint = MainText)
                }
            }
        }
        if (selectedTab != 4) {
            BottomNavigation(selectedTab) { selectedTab = it }
            Spacer(Modifier.height(20.dp))
        }
        if (showSimChooser) {
            AlertDialog(
                onDismissRequest = { showSimChooser = false },
                title = { Text("Choose SIM", color = MainText) },
                text = {
                    Column {
                        simAccounts.forEachIndexed { index, option ->
                            TextButton(onClick = {
                                showSimChooser = false
                                onCall(pendingSimNumber, option.handle)
                            }) {
                                Text("${option.label.ifBlank { "SIM ${index + 1}" }}", color = MainText)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSimChooser = false }) { Text("Cancel") } },
                containerColor = KeyFill
            )
        }
    }
}

@Composable
private fun DialpadContent(
    number: String,
    suggestions: List<PhoneContact>,
    onNumber: (String) -> Unit,
    onSuggestionSelected: (String) -> Unit,
    onCall: (String) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val keypadWidth = minOf(maxWidth, 336.dp)
        val compact = maxHeight < 680.dp
        val reservedHeight = if (suggestions.isEmpty()) 220.dp else 340.dp
        val verticalKeySize = ((maxHeight - reservedHeight) / 4).coerceIn(62.dp, 96.dp)
        val keyDiameter = minOf(((keypadWidth - 48.dp) / 3).coerceAtLeast(62.dp), verticalKeySize)
        Column(Modifier.fillMaxSize().padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
            Row(Modifier.width(keypadWidth).height(54.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    Text(number, color = MainText, fontSize = 30.sp, fontWeight = FontWeight.Light, letterSpacing = 2.sp, maxLines = 1)
                }
                if (number.isNotEmpty()) {
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable { onNumber(number.dropLast(1)) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Backspace, contentDescription = "Delete", tint = MutedText)
                    }
                }
            }
            if (suggestions.isNotEmpty()) {
                Column(Modifier.width(keypadWidth).padding(bottom = 8.dp)) {
                    Text("MATCHING NUMBERS", color = MutedText, fontSize = 9.sp, letterSpacing = 1.6.sp, modifier = Modifier.padding(start = 8.dp, bottom = 3.dp))
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 104.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(suggestions, key = { "${it.id}-${it.number}" }) { contact ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
                                    .clickable { onSuggestionSelected(contact.number) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.055f)), contentAlignment = Alignment.Center) {
                                    Text(contact.name.take(1).uppercase(), color = Gold, fontSize = 12.sp)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(contact.name, color = MainText, fontSize = 12.sp, maxLines = 1)
                                    Text(contact.number, color = MutedText, fontSize = 10.sp, maxLines = 1)
                                }
                                Icon(Icons.Default.Call, contentDescription = "Select number", tint = Gold.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
            val keys = listOf(
                listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ")
            )
            keys.forEach { row ->
                Row(Modifier.width(keypadWidth), horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)) {
                    row.forEach { (digit, letters) -> DialKey(digit, letters, keyDiameter) { onNumber(number + digit) } }
                }
                Spacer(Modifier.height(if (compact) 5.dp else 8.dp))
            }
            Row(Modifier.width(keypadWidth), horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)) {
                DialKey("*", "", keyDiameter) { onNumber(number + "*") }
                DialKey("0", "+", keyDiameter) { onNumber(number + "0") }
                DialKey("#", "", keyDiameter) { onNumber(number + "#") }
            }
            Spacer(Modifier.height(11.dp))
            Box(Modifier.width(keypadWidth), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(68.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF78D18D), CallGreen, Color(0xFF348D50))))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .clickable { onCall(number) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Call, contentDescription = "Call", tint = Color(0xFF090A0E), modifier = Modifier.size(24.dp))
                }
            }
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
            .background(KeyFill.copy(alpha = 0.88f))
            .border(1.dp, KeyStroke, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(digit, color = MainText, fontSize = 27.sp, fontWeight = FontWeight.Light)
            if (letters.isNotEmpty()) {
                Text(letters, color = MutedText, fontSize = 8.sp, letterSpacing = 1.8.sp)
            }
        }
    }
}

@Composable
private fun DataListContent(
    title: String,
    needsPermission: Boolean,
    emptyText: String,
    onGrant: () -> Unit,
    onSelect: (String) -> Unit,
    rows: List<Triple<String, String, String>>
) {
    Column(Modifier.fillMaxSize().padding(top = 34.dp)) {
        Text(title, color = Gold, fontSize = 13.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(18.dp))
        if (needsPermission) PermissionPrompt("Allow access to display your phone data.", onGrant)
        else if (rows.isEmpty()) Text(emptyText, color = MutedText, modifier = Modifier.padding(top = 20.dp))
        else LazyColumn {
            items(rows) { row ->
                ContactRow(row.first, row.second, onClick = { if (row.third.isNotBlank()) onSelect(row.third) })
            }
        }
    }
}


@Composable
private fun SettingsContent(
    isDefaultDialer: Boolean,
    contactsGranted: Boolean,
    callLogGranted: Boolean,
    phoneStateGranted: Boolean,
    onRequestRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onClose: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Settings & privacy", color = Gold, fontSize = 13.sp, letterSpacing = 2.sp)
            TextButton(onClick = onClose) { Text("Close", color = MainText) }
        }
        Spacer(Modifier.height(20.dp))
        Text("Default phone app", color = MainText, fontSize = 16.sp)
        Text(if (isDefaultDialer) "OBSIDIAN CALL is the default dialer" else "Not set as the default dialer",
            color = if (isDefaultDialer) CallGreen else MutedText, fontSize = 13.sp)
        if (!isDefaultDialer) {
            Button(onClick = onRequestRole, modifier = Modifier.padding(top = 8.dp)) {
                Text("Set as default dialer")
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("Permissions", color = MainText, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Text("Contacts: ${if (contactsGranted) "Allowed" else "Not allowed"}", color = MutedText)
        Text("Call history: ${if (callLogGranted) "Allowed" else "Not allowed"}", color = MutedText)
        Text("SIM information: ${if (phoneStateGranted) "Allowed" else "Not allowed"}", color = MutedText)
        Button(onClick = onRequestPermissions, modifier = Modifier.padding(top = 8.dp)) {
            Text("Manage permissions")
        }
        Spacer(Modifier.height(22.dp))
        Text("Privacy", color = MainText, fontSize = 16.sp)
        Text(
            "Contacts and call history are read from this device. Favorite changes are written to your local contacts. This build does not upload this data.",
            color = MutedText, fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        Text("Call recording is not included. Android restricts call audio capture, and availability depends on the device, system version and region.",
            color = MutedText, fontSize = 13.sp)
    }
}

@Composable
private fun ContactsContent(
    contacts: List<PhoneContact>,
    needsPermission: Boolean,
    onGrant: () -> Unit,
    onSelect: (String) -> Unit,
    onFavorite: (PhoneContact) -> Unit,
    onAddContact: () -> Unit,
    onEdit: (Long) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(top = 34.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Contacts", color = Gold, fontSize = 13.sp, letterSpacing = 2.sp)
            TextButton(onClick = onAddContact) { Text("Add contact", color = Gold) }
        }
        Spacer(Modifier.height(18.dp))
        if (needsPermission) {
            PermissionPrompt("Allow access to display and manage your contacts.", onGrant)
        } else if (contacts.isEmpty()) {
            Text("No contacts with phone numbers", color = MutedText, modifier = Modifier.padding(top = 20.dp))
        } else {
            LazyColumn {
                val favorites = contacts.filter { it.starred }
                if (favorites.isNotEmpty()) {
                    item { Text("FAVORITES", color = Gold, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(vertical = 8.dp)) }
                    items(favorites, key = { "fav-${it.id}-${it.number}" }) { contact ->
                        ContactRow(contact.name, contact.number, { onSelect(contact.number) }, contact.starred, {
                            onFavorite(contact)
                        }, { onEdit(contact.id) })
                    }
                    item { Spacer(Modifier.height(14.dp)); Text("ALL CONTACTS", color = MutedText, fontSize = 11.sp, letterSpacing = 1.5.sp, modifier = Modifier.padding(vertical = 8.dp)) }
                }
                items(contacts.filter { !it.starred }, key = { "all-${it.id}-${it.number}" }) { contact ->
                    ContactRow(contact.name, contact.number, { onSelect(contact.number) }, contact.starred, {
                        onFavorite(contact)
                    }, { onEdit(contact.id) })
                }
            }
        }
    }
}

@Composable
private fun PermissionPrompt(message: String, onGrant: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MutedText)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onGrant) { Text("Grant permission") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactRow(name: String, detail: String, onClick: () -> Unit, favorite: Boolean = false, onFavorite: (() -> Unit)? = null, onLongClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(KeyFill), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Gold, fontSize = 16.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = MainText, fontSize = 15.sp)
            Spacer(Modifier.height(3.dp))
            Text(detail, color = MutedText, fontSize = 12.sp)
        }
        if (onFavorite != null) Text(if (favorite) "★" else "☆", color = Gold, fontSize = 22.sp, modifier = Modifier.clickable { onFavorite() }.padding(horizontal = 10.dp))
        Icon(Icons.Default.Call, "Call contact", tint = Gold, modifier = Modifier.size(18.dp))
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(KeyStroke))
}

@Composable
private fun BottomNavigation(selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(34.dp))
            .background(Brush.verticalGradient(listOf(Color(0xB52B2D35), Color(0xD916171D), Color(0xED0C0D12))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.055f))), RoundedCornerShape(34.dp))
            .padding(6.dp)
    ) {
        val slotWidth = maxWidth / 4
        val density = androidx.compose.ui.platform.LocalDensity.current
        val slotPx = with(density) { slotWidth.toPx() }
        var dragPosition by remember { mutableFloatStateOf(selected.toFloat()) }
        var isDragging by remember { mutableStateOf(false) }
        val lensPosition by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (isDragging) dragPosition else selected.toFloat(),
            animationSpec = androidx.compose.animation.core.tween(420),
            label = "glass-lens-position"
        )
        LaunchedEffect(selected) { if (!isDragging) dragPosition = selected.toFloat() }
        Box(
            Modifier.offset(x = slotWidth * lensPosition).width(slotWidth).fillMaxHeight()
                .padding(horizontal = 1.dp, vertical = 1.dp).clip(RoundedCornerShape(27.dp))
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color(0x35D4B46A), Color.White.copy(alpha = 0.055f))))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.07f))), RoundedCornerShape(27.dp))
                .pointerInput(maxWidth, selected) {
                    detectDragGestures(
                        onDragStart = { isDragging = true; dragPosition = selected.toFloat() },
                        onDragEnd = { onSelect(dragPosition.roundToInt().coerceIn(0, 3)); isDragging = false },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, amount -> change.consume(); dragPosition = (dragPosition + amount.x / slotPx).coerceIn(0f, 3f) }
                    )
                }
        ) {
            Box(Modifier.fillMaxWidth(0.62f).height(1.dp).align(Alignment.TopCenter).background(Color.White.copy(alpha = 0.30f), RoundedCornerShape(50)))
        }
        val tabs = listOf(
            Icons.Default.Dialpad to "Dialpad",
            Icons.Default.AccessTime to "Recents",
            Icons.Default.Contacts to "Contacts",
            Icons.Default.Search to "Search"
        )
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, tab ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(27.dp)).clickable { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(tab.first, contentDescription = tab.second, tint = if (selected == index) MainText else MutedText, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(tab.second, color = if (selected == index) MainText else MutedText, fontSize = 10.sp)
                }
            }
        }
    }
}
