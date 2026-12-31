package com.obsidian.call

internal data class PhoneContact(
    val id: String,
    val name: String,
    val number: String,
    val vip: Boolean = false
)

internal data class RecentCall(
    val id: String,
    val name: String,
    val number: String,
    val type: String,
    val date: Long,
    val recordingDuration: String? = null
)

internal data class DialSuggestion(
    val name: String,
    val number: String,
    val callCount: Int,
    val lastUsed: Long
)

internal data class GroupedRecentCall(
    val key: String,
    val name: String,
    val number: String,
    val latestType: String,
    val latestDate: Long,
    val entries: List<RecentCall>
) {
    val count: Int get() = entries.size
    val recordingDuration: String?
        get() = entries.firstOrNull { it.recordingDuration != null }?.recordingDuration
}

internal enum class Screen { Dialpad, Recents, Contacts, Search }

internal enum class RecentsFilter(val label: String) {
    Recents("Recents"),
    Missed("Missed"),
    Blocked("Blocked"),
    Spam("Spam")
}

internal enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

internal data class RecentDaySection(
    val dayStart: Long,
    val groups: List<GroupedRecentCall>
)
