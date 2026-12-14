package com.maxai.jarvis

import android.content.ContentProviderOperation
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import timber.log.Timber
import java.util.Locale

object ContactManager {

    data class ContactMatch(
        val name: String,
        val number: String,
        val type: Int, // Work, Home, etc.
        val typeLabel: String = ""
    )

    fun findContactMatches(context: Context, contactName: String): List<ContactMatch> {
        val matches = mutableListOf<ContactMatch>()
        Timber.d("Searching for contact matches (queryLen=${contactName.length})")
        
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )

        // 1. Try Filter
        val filterUri = Uri.withAppendedPath(
            ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI,
            Uri.encode(contactName),
        )
        try {
            context.contentResolver.query(filterUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val number = cursor.getString(0).replace(Regex("[^0-9+]"), "")
                    val name = cursor.getString(1)
                    val type = cursor.getInt(2)
                    val label = cursor.getString(3)
                    val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, type, label).toString()
                    matches.add(ContactMatch(name, number, type, typeLabel))
                }
            }
        } catch (e: Exception) { Timber.e(e, "Filter search error") }

        // 2. Phonetic/Fuzzy search if no direct matches
        if (matches.isEmpty()) {
            val allContacts = mutableListOf<ContactMatch>()
            try {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val number = cursor.getString(0).replace(Regex("[^0-9+]"), "")
                        val name = cursor.getString(1)
                        val type = cursor.getInt(2)
                        val label = cursor.getString(3)
                        val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, type, label).toString()
                        allContacts.add(ContactMatch(name, number, type, typeLabel))
                    }
                }
            } catch (e: Exception) { Timber.e(e, "Full contact query error") }

            val targetPhonetic = normalizePhonetic(contactName)
            val phoneticMatches = allContacts.filter { 
                normalizePhonetic(it.name).contains(targetPhonetic) || 
                targetPhonetic.contains(normalizePhonetic(it.name))
            }
            matches.addAll(phoneticMatches)
        }

        // 3. Global search fallback
        if (matches.isEmpty()) {
            try {
                val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
                val args = arrayOf("%$contactName%")
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    selection,
                    args,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val number = cursor.getString(0).replace(Regex("[^0-9+]"), "")
                        val name = cursor.getString(1)
                        val type = cursor.getInt(2)
                        val label = cursor.getString(3)
                        val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, type, label).toString()
                        matches.add(ContactMatch(name, number, type, typeLabel))
                    }
                }
            } catch (e: Exception) { Timber.e(e, "Global search error") }
        }

        return matches.distinctBy { it.number }
    }

    /**
     * Normalizes Indian names for better matching (e.g. Amit/Ammit, Neeraj/Niraj)
     */
    private fun normalizePhonetic(name: String): String {
        return name.lowercase(Locale.ROOT)
            .replace("aa", "a")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("y", "i")
            .replace("sh", "s")
            .replace("z", "j")
            .replace("v", "w")
            .replace("w", "v") // Handle both directions for V/W
            .replace("ph", "f")
            .replace("th", "t") // Amit/Amith
            .replace("dh", "d")
            .replace("bh", "b")
            .replace("gh", "g")
            .replace("kh", "k")
            .replace("jh", "j")
            .replace("ch", "c")
            .replace(Regex("h$"), "") // Terminal H (e.g. Amith)
            .replace(Regex("([^a-z0-9])"), "")
    }

    fun addContact(context: Context, name: String, number: String): Boolean {
        Timber.d("Adding contact (nameLen=${name.length})")
        val ops = ArrayList<ContentProviderOperation>()

        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
            .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
            .build())

        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
            .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
            .build())

        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
            .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
            .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
            .build())

        return try {
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Timber.d("Contact added successfully")
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to add contact")
            false
        }
    }

    fun deleteContact(context: Context, name: String): Boolean {
        Timber.d("Deleting contact (nameLen=${name.length})")
        val contactUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(name))
        val cursor = context.contentResolver.query(contactUri, arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null)
        
        return try {
            if (cursor != null && cursor.moveToFirst()) {
                val lookupKey = cursor.getString(0)
                val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, lookupKey)
                context.contentResolver.delete(uri, null, null)
                Timber.d("Contact deleted successfully")
                true
            } else {
                Timber.w("Contact not found for deletion")
                false
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to delete contact")
            false
        } finally {
            cursor?.close()
        }
    }

    fun findContactNumber(context: Context, contactName: String): String? {
        val matches = findContactMatches(context, contactName)
        return matches.firstOrNull()?.number
    }

    fun getFrequentContacts(context: Context, limit: Int = 5): List<ContactMatch> {
        val matches = mutableListOf<ContactMatch>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.TIMES_CONTACTED
        )

        try {
            val sortOrder = "${ContactsContract.CommonDataKinds.Phone.TIMES_CONTACTED} DESC LIMIT $limit"
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val number = cursor.getString(0)?.replace(Regex("[^0-9+]"), "")?.takeIf { it.isNotEmpty() } ?: continue
                    val name = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    val type = cursor.getInt(2)
                    val label = cursor.getString(3)
                    val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.resources,
                        type,
                        label
                    ).toString()
                    matches.add(ContactMatch(name, number, type, typeLabel))
                }
            }
        } catch (e: Exception) { Timber.e(e, "Frequent contacts error") }
        
        return matches
    }
}
