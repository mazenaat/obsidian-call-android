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
