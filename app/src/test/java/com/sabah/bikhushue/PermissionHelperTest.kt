package com.sabah.bikhushue

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionHelperTest {

    @Test
    fun testPermissionKeys() {
        assertEquals("permission_prefs", PermissionHelper.PREFS_NAME)
        assertEquals("denied_notifications", PermissionHelper.KEY_DENIED_NOTIFICATIONS)
        assertEquals("denied_location", PermissionHelper.KEY_DENIED_LOCATION)
        assertEquals("denied_exact_alarm", PermissionHelper.KEY_DENIED_EXACT_ALARM)
    }
}
