package com.maxai.jarvis

import android.content.ContentResolver
import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.isNull
import org.mockito.Mock
import org.mockito.Mockito.*
import org.mockito.MockitoAnnotations

class ContactManagerTest {

    private lateinit var context: Context
    
    @Mock
    private lateinit var mockContentResolver: ContentResolver

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        // Use spy of real context to get real resources but mock content resolver
        context = spy(InstrumentationRegistry.getInstrumentation().targetContext)
        doReturn(mockContentResolver).`when`(context).contentResolver
    }

    @Test
    fun testContactSearchReturnsCorrectMatches() {
        val contactName = "Mukul"
        val mockNumber = "9876543210"
        
        val cursor = MatrixCursor(arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        ))
        val row = arrayOf<Any?>(mockNumber, "Mukul Saini", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE, "Mobile")
        cursor.addRow(row)

        `when`(mockContentResolver.query(any(), any(), any(), any(), any())).thenReturn(cursor)

        val matches = ContactManager.findContactMatches(context, contactName)
        
        assertEquals(1, matches.size)
        assertEquals("Mukul Saini", matches[0].name)
        assertEquals("9876543210", matches[0].number)
    }

    @Test
    fun testContactNumberExtraction() {
        val contactName = "Papa"
        val mockNumber = "+919999999999"
        
        val cursor = MatrixCursor(arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        ))
        val row = arrayOf<Any?>(mockNumber, "Papa", ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE, "Mobile")
        cursor.addRow(row)

        `when`(mockContentResolver.query(any(), any(), any(), any(), any())).thenReturn(cursor)

        val number = ContactManager.findContactNumber(context, contactName)
        assertNotNull(number)
        assertEquals("+919999999999", number)
    }
}
