package com.civicos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    private fun v(s: String) = AppVersion.parse(s)!!

    @Test
    fun comparesByNumber() {
        assertTrue(v("v0.10.0") > v("0.9.9"))
        assertTrue(v("0.13.1") > v("0.13"))
        assertEquals(0, v("0.13").compareTo(v("v0.13.0")))
    }

    @Test
    fun rejectsWhatIsNotARelease() {
        listOf("", "v1", "1.0-beta", "../1.0", "99999999999.0").forEach { assertNull(it, AppVersion.parse(it)) }
    }
}
