package com.obsidian.call

import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

internal fun hasPermission(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

internal fun readContacts(context: Context): List<PhoneContact> {
    val result = mutableListOf<PhoneContact>()
    val cursor = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        null,
        null,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
    )
    cursor?.use {
        val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
        val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        if (idIdx < 0 || nameIdx < 0 || numIdx < 0) return@use
        while (it.moveToNext()) {
            val id = it.getString(idIdx) ?: continue
            val name = it.getString(nameIdx) ?: "Unknown"
            val number = it.getString(numIdx) ?: ""
            result.add(PhoneContact(id, name, number))
        }
    }
    return result.distinctBy { it.number.filter(Char::isDigit).ifBlank { it.id } }
}

internal fun readRecents(context: Context): List<RecentCall> {
    val result = mutableListOf<RecentCall>()
    val limitedUri = CallLog.Calls.CONTENT_URI.buildUpon()
        .appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, "1000")
        .build()
    val cursor = context.contentResolver.query(
        limitedUri,
        arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE
        ),
        null,
        null,
        CallLog.Calls.DATE + " DESC"
    )
    cursor?.use {
        val idIdx = it.getColumnIndex(CallLog.Calls._ID)
        val nameIdx = it.getColumnIndex(CallLog.Calls.CACHED_NAME)
        val numIdx = it.getColumnIndex(CallLog.Calls.NUMBER)
        val typeIdx = it.getColumnIndex(CallLog.Calls.TYPE)
        val dateIdx = it.getColumnIndex(CallLog.Calls.DATE)
        if (idIdx < 0 || nameIdx < 0 || numIdx < 0 || typeIdx < 0 || dateIdx < 0) return@use
        while (it.moveToNext()) {
            val id = it.getString(idIdx) ?: continue
            val name = it.getString(nameIdx) ?: ""
            val number = it.getString(numIdx) ?: ""
            val type = when (it.getInt(typeIdx)) {
                CallLog.Calls.INCOMING_TYPE -> "Incoming"
                CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                CallLog.Calls.MISSED_TYPE -> "Missed"
                CallLog.Calls.BLOCKED_TYPE -> "Blocked"
                else -> "Other"
            }
            val date = it.getLong(dateIdx)
            result.add(RecentCall(id, name.ifBlank { number }, number, type, date))
        }
    }
    return result
}


/**
 * Builds calendar-day and per-number groups off the UI thread.
 * Invoke from Dispatchers.IO after readRecents().
 */
internal fun buildRecentDaySections(recents: List<RecentCall>): List<RecentDaySection> {
    if (recents.isEmpty()) return emptyList()

    fun dayStart(timestamp: Long): Long = java.util.Calendar.getInstance().apply {
        timeInMillis = timestamp
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun normalizedNumber(call: RecentCall): String =
        call.number.filter(Char::isDigit).ifBlank { call.number.trim().lowercase() }

    val sorted = recents.sortedByDescending { it.date }
    val consecutiveGroups = mutableListOf<List<RecentCall>>()
    var current = mutableListOf(sorted.first())

    for (index in 1 until sorted.size) {
        val previous = current.last()
        val next = sorted[index]
        val sameNumber = normalizedNumber(previous) == normalizedNumber(next)
        val sameDay = dayStart(previous.date) == dayStart(next.date)
        if (sameNumber && sameDay) {
            current.add(next)
        } else {
            consecutiveGroups.add(current.toList())
            current = mutableListOf(next)
        }
    }
    consecutiveGroups.add(current.toList())

    return consecutiveGroups
        .groupBy { dayStart(it.first().date) }
        .toSortedMap(compareByDescending<Long> { it })
        .map { (day, groups) ->
            RecentDaySection(
                dayStart = day,
                groups = groups.map { entries ->
                    val latest = entries.first()
                    GroupedRecentCall(
                        key = normalizedNumber(latest) + "_" + latest.id,
                        name = latest.name.ifBlank { latest.number },
                        number = latest.number,
                        latestType = latest.type,
                        latestDate = latest.date,
                        entries = entries
                    )
                }
            )
        }
}

/**
 * Prepares the ranked dialer suggestion index away from the UI thread.
 * Contacts provide names; call-log frequency and latest use determine ranking.
 */
internal fun buildDialSuggestions(
    contacts: List<PhoneContact>,
    recents: List<RecentCall>
): List<DialSuggestion> {
    if (contacts.isEmpty() && recents.isEmpty()) return emptyList()
    val recentByNumber = recents
        .mapNotNull { call ->
            call.number.filter(Char::isDigit).takeIf { it.isNotBlank() }?.let { it to call }
        }
        .groupBy({ it.first }, { it.second })
    val entriesByNumber = (contacts.map { it.name to it.number } + recents.map { it.name to it.number })
        .mapNotNull { (name, number) ->
            number.filter(Char::isDigit).takeIf { it.isNotBlank() }?.let { normalized ->
                normalized to (name to number)
            }
        }
        .groupBy({ it.first }, { it.second })
    return entriesByNumber.map { (normalized, rows) ->
        val recentRows = recentByNumber[normalized].orEmpty()
        DialSuggestion(
            name = rows.firstOrNull { it.first.isNotBlank() }?.first ?: normalized,
            number = rows.firstOrNull()?.second ?: normalized,
            callCount = recentRows.size,
            lastUsed = recentRows.maxOfOrNull { it.date } ?: 0L
        )
    }.sortedWith(
        compareByDescending<DialSuggestion> { it.callCount }
            .thenByDescending { it.lastUsed }
            .thenBy { it.name.lowercase() }
    )
}
