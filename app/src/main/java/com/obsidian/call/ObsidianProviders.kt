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
    val cursor = context.contentResolver.query(
        CallLog.Calls.CONTENT_URI,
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
    return recents.groupBy { call ->
        java.util.Calendar.getInstance().apply {
            timeInMillis = call.date
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }.toSortedMap(compareByDescending<Long> { it }).map { (dayStart, dayCalls) ->
        val groups = dayCalls.groupBy { it.number.ifBlank { it.name } }
            .map { (key, entries) ->
                val sorted = entries.sortedByDescending { it.date }
                val latest = sorted.first()
                GroupedRecentCall(
                    key = key,
                    name = latest.name.ifBlank { latest.number },
                    number = latest.number,
                    latestType = latest.type,
                    latestDate = latest.date,
                    entries = sorted
                )
            }.sortedByDescending { it.latestDate }
        RecentDaySection(dayStart, groups)
    }
}
