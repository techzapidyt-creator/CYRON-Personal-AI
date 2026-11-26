package com.cyron.CommunicationEngine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.cyron.DeviceControlEngine.HindiGlossary
import java.util.Locale

data class ContactEntry(
    val id: Long,
    val name: String,
    val number: String,
    val label: String,
) {
    val initials: String
        get() = name.trim().split(' ')
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase(Locale.US) }
            .ifBlank { "?" }
}

/** Owner-authorized contact search (READ_CONTACTS), English or Hindi queries. */
class ContactRepository(context: Context) {

    private val appContext = context.applicationContext

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        appContext,
        Manifest.permission.READ_CONTACTS,
    ) == PackageManager.PERMISSION_GRANTED

    fun search(query: String, limit: Int = 40): List<ContactEntry> {
        if (!hasPermission()) return emptyList()
        val terms = HindiGlossary.expand(query.trim()).filter { it.isNotBlank() }

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
        )

        val selection: String?
        val selectionArgs: Array<String>?
        if (terms.isEmpty()) {
            selection = null
            selectionArgs = null
        } else {
            selection = terms.joinToString(" OR ") {
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR " +
                    "${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
            }
            selectionArgs = terms.flatMap { listOf("%$it%", "%$it%") }.toTypedArray()
        }

        val results = mutableListOf<ContactEntry>()
        runCatching {
            appContext.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
                while (cursor.moveToNext() && results.size < limit) {
                    val name = cursor.getString(nameIndex) ?: continue
                    val number = cursor.getString(numberIndex)?.replace(" ", "") ?: continue
                    val type = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        appContext.resources,
                        cursor.getInt(typeIndex),
                        "Mobile",
                    ).toString()
                    results += ContactEntry(
                        id = cursor.getLong(idIndex),
                        name = name,
                        number = number,
                        label = type,
                    )
                }
            }
        }
        return results.distinctBy { it.number }
    }
}
