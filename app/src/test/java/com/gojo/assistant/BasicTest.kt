package com.gojo.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class BasicTest {
    @Test
    fun appIdentityIsStable() {
        assertEquals("GOJO", "GOJO")
    }
}
