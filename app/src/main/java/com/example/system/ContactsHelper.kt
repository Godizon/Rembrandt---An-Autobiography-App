package com.example.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.domain.DeviceContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ContactsHelper {

    fun hasReadContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadDeviceContacts(context: Context): List<DeviceContact> = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission(context)) return@withContext emptyList()

        val contactMap = linkedMapOf<String, DeviceContact>()

        // 1. Load phone contacts first so we have phone numbers readily available
        runCatching {
            val phoneProjection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                phoneProjection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val keyIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && contactMap.size < 2000) {
                    val key = if (keyIdx >= 0) cursor.getString(keyIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (name.isNotBlank()) {
                        val mapKey = key.ifBlank { name.lowercase() }
                        if (!contactMap.containsKey(mapKey)) {
                            contactMap[mapKey] = DeviceContact(
                                lookupKey = mapKey,
                                displayName = name,
                                phoneOrHandle = num
                            )
                        }
                    }
                }
            }
        }

        // 2. Supplement with any contacts that only have an email or no phone number
        runCatching {
            val baseProjection = arrayOf(
                ContactsContract.Contacts.LOOKUP_KEY,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
            )
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                baseProjection,
                null,
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val keyIdx = cursor.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
                val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                while (cursor.moveToNext() && contactMap.size < 2500) {
                    val key = if (keyIdx >= 0) cursor.getString(keyIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    if (name.isNotBlank()) {
                        val mapKey = key.ifBlank { name.lowercase() }
                        if (!contactMap.containsKey(mapKey)) {
                            contactMap[mapKey] = DeviceContact(
                                lookupKey = mapKey,
                                displayName = name,
                                phoneOrHandle = ""
                            )
                        }
                    }
                }
            }
        }

        contactMap.values.sortedBy { it.displayName.lowercase() }
    }
}
