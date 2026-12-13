package com.obsidian.call

import android.content.Context
import android.content.ContentValues
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telecom.PhoneAccount
import android.telecom.TelecomManager

data class PhoneContact(
    val id: Long,
    val name: String,
    val number: String,
    val starred: Boolean
)

data class SimOption(val handle: PhoneAccountHandle, val label: String)

data class RecentCall(
    val id: Long,
    val name: String,
    val number: String,
    val type: Int,
    val dateMillis: Long,
    val durationSeconds: Long
)

object TelephonyData {
    fun phoneAccounts(context: Context): List<SimOption> {
        return try {
            val telecom = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
            telecom.callCapablePhoneAccounts.mapNotNull { handle ->
                val account = telecom.getPhoneAccount(handle)
                if (account == null || !account.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)) null
                else SimOption(handle, account.label?.toString()?.takeIf { it.isNotBlank() } ?: handle.id)
            }
        } catch (_: SecurityException) { emptyList() }
    }

    fun setFavorite(context: Context, contactId: Long, favorite: Boolean): Boolean {
        return try {
            val values = ContentValues().apply {
                put(ContactsContract.Contacts.STARRED, if (favorite) 1 else 0)
            }
            context.contentResolver.update(
                ContactsContract.Contacts.CONTENT_URI,
                values,
                ContactsContract.Contacts._ID + "=?",
                arrayOf(contactId.toString())
            ) > 0
        } catch (_: SecurityException) { false }
    }

    fun contacts(context: Context): List<PhoneContact> {
        val result = mutableListOf<PhoneContact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.Contacts.STARRED
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection, null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val starCol = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)
                while (cursor.moveToNext()) {
                    val number = cursor.getString(numberCol).orEmpty()
                    if (number.isNotBlank()) result += PhoneContact(
                        cursor.getLong(idCol),
                        cursor.getString(nameCol).orEmpty().ifBlank { number },
                        number,
                        starCol >= 0 && cursor.getInt(starCol) == 1
                    )
                }
            }
        } catch (_: SecurityException) { }
        return result.distinctBy { it.id to it.number }
    }

    fun recentCalls(context: Context, limit: Int = 100): List<RecentCall> {
        val result = mutableListOf<RecentCall>()
        val projection = arrayOf(
            CallLog.Calls._ID, CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION
        )
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI, projection, null, null,
                CallLog.Calls.DATE + " DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(CallLog.Calls._ID)
                val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val numberCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durationCol = cursor.getColumnIndex(CallLog.Calls.DURATION)
                while (cursor.moveToNext() && result.size < limit) {
                    result += RecentCall(
                        cursor.getLong(idCol),
                        cursor.getString(nameCol).orEmpty(),
                        cursor.getString(numberCol).orEmpty(),
                        cursor.getInt(typeCol),
                        cursor.getLong(dateCol),
                        cursor.getLong(durationCol)
                    )
                }
            }
        } catch (_: SecurityException) { }
        return result
    }
}
