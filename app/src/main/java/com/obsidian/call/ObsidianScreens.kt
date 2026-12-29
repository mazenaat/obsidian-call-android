package com.obsidian.call

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import java.text.DateFormat
import java.util.Date

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun DialpadPage(
    number: String,
    contacts: List<PhoneContact>,
    recents: List<RecentCall>,
    hapticsEnabled: Boolean,
    add: (String) -> Unit,
    del: () -> Unit,
    call: () -> Unit,
    hazeState: HazeState,
    searchQuery: String = "",
    selectContact: (String) -> Unit = add,
    clearAll: () -> Unit
) {
    val digits = number.filter(Char::isDigit)
    val suggestions = remember(number, contacts, recents, searchQuery) {
        if (digits.isBlank()) emptyList() else {
            val all = contacts.map { it.name to it.number } + recents.map { it.name to it.number }
            all.filter { it.second.filter(Char::isDigit).startsWith(digits) }
                .groupBy { it.second.filter(Char::isDigit) }
                .map { (normalized, rows) ->
                    val recentRows = recents.filter { it.number.filter(Char::isDigit) == normalized }
                    DialSuggestion(
                        name = rows.firstOrNull { it.first.isNotBlank() }?.first ?: normalized,
                        number = rows.firstOrNull()?.second ?: normalized,
                        callCount = recentRows.size,
                        lastUsed = recentRows.maxOfOrNull { it.date } ?: 0L
                    )
                }
                .sortedWith(compareByDescending<DialSuggestion> { it.callCount }
                    .thenByDescending { it.lastUsed }
                    .thenBy { it.name.lowercase() })
                .take(4)
        }
    }
    val ghostSuffix = suggestions.firstOrNull()?.number?.filter(Char::isDigit)?.let { candidate ->
        if (candidate.startsWith(digits) && candidate.length > digits.length) candidate.substring(digits.length) else null
    }

    Column(Modifier.fillMaxSize().padding(top = 8.dp, bottom = 92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.size(48.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (number.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(number, color = obsidianPrimary(), fontSize = if (number.length > 13) 30.sp else 42.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!ghostSuffix.isNullOrEmpty()) {
                                Text(
                                    ghostSuffix,
                                    color = obsidianPrimary().copy(alpha = .35f),
                                    fontSize = if (number.length > 13) 30.sp else 42.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip
                                )
                            }
                        }
                    }
                }
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (number.isNotEmpty()) {
                        Box(
                            Modifier.size(width = 46.dp, height = 38.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (LocalObsidianDark.current) Color(0xFF302C27) else Color(0xFFE7E0D5))
                                .combinedClickable(onClick = del, onLongClick = { clearAll() }),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Backspace, "Delete one digit; hold to clear", tint = obsidianPrimary(), modifier = Modifier.size(18.dp)) }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = suggestions.isNotEmpty(),
                enter = fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                    slideInVertically(initialOffsetY = { -it / 12 }, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium)) +
                    slideOutVertically(targetOffsetY = { -it / 12 }, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
            ) {
                Column(Modifier.fillMaxWidth().animateContentSize(animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    suggestions.forEach { suggestion ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (LocalObsidianDark.current) Color(0xFF292622) else Color(0xFFEDE7DD)).clickable { selectContact(suggestion.number) }.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(suggestion.name)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(suggestion.name, fontSize = 13.sp, color = obsidianPrimary())
                                Text(suggestion.number, fontSize = 11.sp, color = obsidianSecondary())
                            }
                            Icon(Icons.Default.Call, null, tint = obsidianSecondary(), modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        val keys = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "*" to "", "0" to "+", "#" to "")
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            keys.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (digit, letters) ->
                        GlassKey(digit, letters, { add(digit) }, hazeState, hapticsEnabled, Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.size(84.dp).shadow(10.dp, CircleShape).clip(CircleShape)
                .hazeEffect(state = hazeState, style = HazeStyle(Color(0xFF35C58C).copy(alpha = .12f), HazeTint(Color(0xFF6FE2B5).copy(alpha = .18f)), 30.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF8CE8C5).copy(alpha = .52f), Color(0xFF20B981).copy(alpha = .38f))))
                .clickable { call() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.Call, "Call", tint = Color.White, modifier = Modifier.size(32.dp)) }
    }
}

@Composable
private fun GlassKey(
    n: String,
    letters: String,
    click: () -> Unit,
    hazeState: HazeState,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "key-press"
    )
    val cornerRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (pressed) 22.dp else 32.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "key-corner"
    )
    val keyShape = RoundedCornerShape(cornerRadius)
    val haptics = LocalHapticFeedback.current
    Column(
        modifier.height(95.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(keyShape)
            .hazeEffect(state = hazeState, style = HazeStyle(Color.White.copy(alpha = .14f), HazeTint(Color.White.copy(alpha = .28f)), 26.dp))
            .background(Brush.verticalGradient(if (LocalObsidianDark.current) listOf(Color(0xFF38332D).copy(alpha = .82f), Color(0xFF242220).copy(alpha = .90f)) else listOf(Color.White.copy(alpha = .42f), Color.White.copy(alpha = .14f))))
            .border(1.dp, Brush.linearGradient(if (LocalObsidianDark.current) listOf(Color.White.copy(alpha = .28f), Color.White.copy(alpha = .08f), Color.White.copy(alpha = .18f)) else listOf(Color.White.copy(alpha = .92f), Color.White.copy(alpha = .20f), Color.White.copy(alpha = .50f))), keyShape)
            .clickable(interactionSource = interaction, indication = null) {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                click()
            },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text(n, fontSize = 34.sp, color = obsidianPrimary())
        if (letters.isNotEmpty()) Text(letters, fontSize = 9.sp, color = obsidianSecondary(), letterSpacing = 1.4.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecentsPage(
    recents: List<RecentCall>, blockedNumbers: Set<String>, spamNumbers: Set<String>, search: String,
    onSearchChange: (String) -> Unit, hazeState: HazeState, onCall: (String) -> Unit, onMessage: (String) -> Unit,
    onCopy: (String) -> Unit, onDeleteGroup: (GroupedRecentCall) -> Unit, onBlock: (String) -> Unit,
    onMarkSpam: (String) -> Unit, onOpenHistory: (GroupedRecentCall) -> Unit,
    onUnblock: (String) -> Unit, showCallCounts: Boolean
) {
    var filter by remember { mutableStateOf(RecentsFilter.Recents) }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    val visibleCalls = remember(recents, blockedNumbers, spamNumbers, filter, search) {
        recents.filter { item ->
            val matchesFilter = when (filter) {
                RecentsFilter.Recents -> true
                RecentsFilter.Missed -> item.type == "Missed"
                RecentsFilter.Blocked -> blockedNumbers.contains(item.number) || item.type == "Blocked"
                RecentsFilter.Spam -> spamNumbers.contains(item.number) || item.type == "Spam"
            }
            val matchesSearch = search.isBlank() || item.name.contains(search, true) || item.number.contains(search)
            matchesFilter && matchesSearch
        }
    }
    val byDay = remember(visibleCalls) {
        visibleCalls.groupBy { call ->
            java.util.Calendar.getInstance().apply {
                timeInMillis = call.date
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
        }.toSortedMap(compareByDescending<Long> { it })
    }
    Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
        Text("Recents", fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = obsidianPrimary())
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecentsFilter.entries.forEach { f ->
                val selected = f == filter
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (selected) {
                            if (LocalObsidianDark.current) Color(0xFF494239) else Color(0xFFE1D8C9)
                        } else {
                            if (LocalObsidianDark.current) Color(0xFF211F1C) else Color(0xFFECE7DE)
                        })
                        .clickable { filter = f }
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text(f.label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = obsidianPrimary())
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
            byDay.forEach { (day, dayCalls) ->
                val dayGroups = dayCalls.groupBy { it.number.ifBlank { it.name } }.map { (key, entries) ->
                    val sorted = entries.sortedByDescending { it.date }
                    val first = sorted.first()
                    GroupedRecentCall(key, first.name.ifBlank { first.number }, first.number, first.type, first.date, sorted)
                }.sortedByDescending { it.latestDate }
                item(key = "day_$day") {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(daySectionLabel(day), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = obsidianSecondary())
                        Spacer(Modifier.weight(1f))
                        if (showCallCounts) Text("\${dayCalls.size} calls", fontSize = 12.sp, color = obsidianSecondary())
                    }
                }
                items(dayGroups, key = { "\${day}_\${it.key}" }) { group ->
                    var menuOpen by remember { mutableStateOf(false) }
                    val isExpanded = expandedKey == "\${day}_\${group.key}"
                    val isBlocked = blockedNumbers.contains(group.number)
                    val missed = group.latestType == "Missed"
                    SwipeActionGlassCard(
                        hazeState,
                        { onCall(group.number) },
                        { onMessage(group.number) },
                        { expandedKey = if (isExpanded) null else "\${day}_\${group.key}" },
                        { menuOpen = !menuOpen }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(group.name)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(group.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (missed) Color(0xFFE35B5B) else obsidianPrimary(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (group.count > 1 && showCallCounts) {
                                            Spacer(Modifier.width(6.dp))
                                            Text("×\${group.count}", fontSize = 11.sp, color = obsidianSecondary())
                                        }
                                        if (isBlocked) {
                                            Spacer(Modifier.width(5.dp))
                                            Icon(Icons.Default.Block, "Blocked", tint = Color(0xFFE35B5B), modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    Text("\${group.number} · \${group.latestType}", fontSize = 12.sp, color = if (missed) Color(0xFFE35B5B) else obsidianSecondary())
                                }
                                Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(group.latestDate)), fontSize = 11.sp, color = obsidianSecondary())
                                IconButton(onClick = { menuOpen = !menuOpen }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.MoreHoriz, "Actions", tint = obsidianSecondary())
                                }
                            }
                            AnimatedVisibility(isExpanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HorizontalDivider(color = obsidianSecondary().copy(alpha = .20f))
                                    group.entries.forEach { entry ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(entry.type, fontSize = 12.sp, color = if (entry.type == "Missed") Color(0xFFE35B5B) else obsidianSecondary())
                                            Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.date)), fontSize = 11.sp, color = obsidianSecondary())
                                        }
                                    }
                                }
                            }
                            AnimatedVisibility(menuOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                InlineCardActions(
                                    actions = listOf(
                                        Triple("Call", Icons.Default.Call) { onCall(group.number) },
                                        Triple("Message", Icons.Default.Sms) { onMessage(group.number) },
                                        Triple("Copy", Icons.Default.ContentCopy) { onCopy(group.number) },
                                        Triple(if (isBlocked) "Unblock" else "Block", if (isBlocked) Icons.Default.CheckCircle else Icons.Default.Block) { if (isBlocked) onUnblock(group.number) else onBlock(group.number) },
                                        Triple("History", Icons.Default.History) { onOpenHistory(group) },
                                        Triple("Delete", Icons.Default.Delete) { onDeleteGroup(group) }
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun daySectionLabel(timestamp: Long): String {
    val target = java.util.Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }
    val yesterday = today.clone() as java.util.Calendar
    yesterday.add(java.util.Calendar.DAY_OF_YEAR, -1)
    return when (target.timeInMillis) {
        today.timeInMillis -> "Today"
        yesterday.timeInMillis -> "Yesterday"
        else -> DateFormat.getDateInstance(DateFormat.FULL).format(Date(timestamp))
    }
}

@Composable
private fun InlineCardActions(actions: List<Triple<String, androidx.compose.ui.graphics.vector.ImageVector, () -> Unit>>) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        actions.forEach { (label, icon, action) ->
            Row(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (LocalObsidianDark.current) Color(0xFF38332D) else Color(0xFFE5DED2))
                    .clickable { action() }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = if (label == "Delete") Color(0xFFE35B5B) else obsidianSecondary(), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(label, fontSize = 11.sp, color = if (label == "Delete") Color(0xFFE35B5B) else obsidianPrimary())
            }
        }
    }
}

@Composable
internal fun ContactsPage(
    contacts: List<PhoneContact>, search: String, onSearchChange: (String) -> Unit, hazeState: HazeState,
    askPermissions: () -> Unit, onCall: (String) -> Unit, onMessage: (String) -> Unit, onCopy: (String) -> Unit,
    onEditContact: (PhoneContact) -> Unit, onDeleteContact: (PhoneContact) -> Unit,
    blockedNumbers: Set<String>, onBlock: (String) -> Unit, onUnblock: (String) -> Unit
) {
    var editing by remember { mutableStateOf<PhoneContact?>(null) }
    var historyContact by remember { mutableStateOf<PhoneContact?>(null) }
    val filtered = remember(contacts, search) { contacts.filter { search.isBlank() || it.name.contains(search, true) || it.number.contains(search) } }
    Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Contacts", fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = obsidianPrimary())
            if (contacts.isEmpty()) TextButton(onClick = askPermissions) { Text("Grant Access") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(filtered, key = { it.id }) { contact ->
                var menuOpen by remember { mutableStateOf(false) }
                val isBlocked = blockedNumbers.contains(contact.number)
                SwipeActionGlassCard(hazeState, { onCall(contact.number) }, { onMessage(contact.number) }, { editing = contact }, { menuOpen = !menuOpen }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(contact.name)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(contact.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = obsidianPrimary())
                                Text(contact.number, fontSize = 12.sp, color = obsidianSecondary())
                            }
                            if (isBlocked) Icon(Icons.Default.Block, "Blocked", tint = Color(0xFFE35B5B), modifier = Modifier.size(17.dp))
                            IconButton(onClick = { menuOpen = !menuOpen }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.MoreHoriz, "Actions", tint = obsidianSecondary())
                            }
                        }
                        AnimatedVisibility(menuOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                            InlineCardActions(
                                actions = listOf(
                                    Triple("Call", Icons.Default.Call) { onCall(contact.number) },
                                    Triple("Message", Icons.Default.Sms) { onMessage(contact.number) },
                                    Triple("Edit", Icons.Default.Edit) { editing = contact },
                                    Triple("Copy", Icons.Default.ContentCopy) { onCopy(contact.number) },
                                    Triple(if (isBlocked) "Unblock" else "Block", if (isBlocked) Icons.Default.CheckCircle else Icons.Default.Block) { if (isBlocked) onUnblock(contact.number) else onBlock(contact.number) },
                                    Triple("History", Icons.Default.History) { historyContact = contact },
                                    Triple("Delete", Icons.Default.Delete) { onDeleteContact(contact) }
                                )
                            )
                        }
                    }
                }
            }
        }
    }
    editing?.let { current ->
        var nameInput by remember(current.id) { mutableStateOf(current.name) }
        var numberInput by remember(current.id) { mutableStateOf(current.number) }
        AlertDialog({ editing = null }, title = { Text("Edit Contact") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(nameInput, { nameInput = it }, label = { Text("Name") }); OutlinedTextField(numberInput, { numberInput = it }, label = { Text("Number") }) } },
            confirmButton = { TextButton({ onEditContact(current.copy(name = nameInput.trim(), number = numberInput.trim())); editing = null }) { Text("Save") } },
            dismissButton = { TextButton({ editing = null }) { Text("Cancel") } })
    }
    historyContact?.let { contact ->
        val history = remember(contact, contacts) { emptyList<RecentCall>() }
        AlertDialog({ historyContact = null }, title = { Text(contact.name) }, text = { Text("Number: \${contact.number}") }, confirmButton = { TextButton({ historyContact = null }) { Text("Close") } })
    }
}

@Composable
internal fun SearchPage(
    query: String,
    onQueryChange: (String) -> Unit,
    contacts: List<PhoneContact>,
    recents: List<RecentCall>,
    hazeState: HazeState,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    val matchedContacts = remember(query, contacts) {
        if (query.isBlank()) contacts else contacts.filter {
            it.name.contains(query, true) || it.number.contains(query)
        }
    }
    val matchedRecents = remember(query, recents) {
        if (query.isBlank()) recents else recents.filter {
            it.name.contains(query, true) ||
                it.number.contains(query) ||
                it.type.contains(query, true)
        }
    }

    Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
        Text("Search", fontSize = 28.sp, color = obsidianPrimary())
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search contacts, numbers, history...") },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (matchedContacts.isNotEmpty()) {
                item { Text("Contacts (${matchedContacts.size})", fontSize = 13.sp, color = obsidianSecondary()) }
                items(matchedContacts, key = { "c_${it.id}" }) { c ->
                    SwipeActionGlassCard(
                        hazeState = hazeState,
                        onSwipeLeftToRight = { onCall(c.number) },
                        onSwipeRightToLeft = { onMessage(c.number) },
                        onClick = { onCall(c.number) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(c.name)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(c.name, fontSize = 15.sp, color = obsidianPrimary())
                                Text(c.number, fontSize = 12.sp, color = obsidianSecondary())
                            }
                        }
                    }
                }
            }
            if (matchedRecents.isNotEmpty()) {
                item { Text("Recents (${matchedRecents.size})", fontSize = 13.sp, color = obsidianSecondary()) }
                items(matchedRecents, key = { "r_${it.id}" }) { r ->
                    SwipeActionGlassCard(
                        hazeState = hazeState,
                        onSwipeLeftToRight = { onCall(r.number) },
                        onSwipeRightToLeft = { onMessage(r.number) },
                        onClick = { onCall(r.number) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(r.name)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(r.name, fontSize = 15.sp, color = obsidianPrimary())
                                Text("${r.number} · ${r.type}", fontSize = 12.sp, color = obsidianSecondary())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassContextMenu(title: String, onDismiss: () -> Unit, actions: List<Pair<String, () -> Unit>>) {
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.verticalGradient(if (LocalObsidianDark.current) listOf(Color(0xFF38332D), Color(0xFF211F1C)) else listOf(Color.White.copy(alpha = .88f), Color(0xFFECE7DE).copy(alpha = .82f)))).border(1.dp, Color.White.copy(alpha = if (LocalObsidianDark.current) .24f else .95f), RoundedCornerShape(26.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = obsidianPrimary())
            actions.forEach { (label, action) -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { action() }.padding(horizontal = 12.dp, vertical = 13.dp)) { Text(label, color = if (label == "Delete") Color(0xFFD14343) else obsidianPrimary(), fontSize = 15.sp) } }
        }
    }
}

@Composable
internal fun SettingsSheet(
    onClose: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    blockedNumbers: Set<String>,
    onUnblock: (String) -> Unit,
    hapticsEnabled: Boolean,
    onHapticsChange: (Boolean) -> Unit,
    showCallCounts: Boolean,
    onShowCallCountsChange: (Boolean) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(
        Modifier.fillMaxSize()
            .background(if (LocalObsidianDark.current) Color(0xFF141312) else Color(0xFFF6F2EA))
            .statusBarsPadding().padding(horizontal = 20.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = obsidianPrimary())
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = obsidianPrimary()) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Appearance", color = obsidianSecondary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = mode == themeMode
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Color(0xFFB9A58A).copy(alpha = .32f) else if (LocalObsidianDark.current) Color(0xFF24211E) else Color(0xFFECE7DE))
                                .clickable { onThemeModeChange(mode) }.padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(mode.label, color = obsidianPrimary(), fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Blocked numbers", color = obsidianSecondary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (blockedNumbers.isEmpty()) {
                    Text("No numbers in the app's local block list.", color = obsidianPrimary(), fontSize = 14.sp)
                } else {
                    blockedNumbers.sorted().forEach { number ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (LocalObsidianDark.current) Color(0xFF24211E) else Color(0xFFECE7DE)).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Block, null, tint = Color(0xFFE35B5B), modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(9.dp))
                            Text(number, color = obsidianPrimary(), modifier = Modifier.weight(1f), fontSize = 14.sp)
                            TextButton(onClick = { onUnblock(number) }) { Text("Unblock") }
                        }
                    }
                }
                Text("This list is stored by OBSIDIAN CALL. It does not yet block calls at Android system level.", color = obsidianSecondary(), fontSize = 11.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Display", color = obsidianSecondary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Show call counts", color = obsidianPrimary(), fontSize = 14.sp)
                        Text("Show totals for each day and repeated number.", color = obsidianSecondary(), fontSize = 11.sp)
                    }
                    Switch(checked = showCallCounts, onCheckedChange = onShowCallCountsChange)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sound & vibration", color = obsidianSecondary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Keypad haptics", color = obsidianPrimary(), fontSize = 14.sp)
                        Text("Vibration feedback when tapping digits.", color = obsidianSecondary(), fontSize = 11.sp)
                    }
                    Switch(checked = hapticsEnabled, onCheckedChange = onHapticsChange)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Accounts", color = obsidianSecondary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Manage SIM and synced accounts in Android settings.", color = obsidianPrimary(), fontSize = 13.sp)
                TextButton(onClick = { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SYNC_SETTINGS)) } }) {
                    Text("Open Android account settings")
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Call recording", color = obsidianSecondary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Unavailable in this build. Android and carrier restrictions vary; no recording control is exposed until a supported recording implementation is added.", color = obsidianPrimary(), fontSize = 12.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Incoming calls", color = obsidianSecondary(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Incoming-call screens and answer/reject behavior are currently handled by the system phone app. OBSIDIAN CALL currently provides outgoing dialing and local contact/call-log views.", color = obsidianPrimary(), fontSize = 12.sp)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
