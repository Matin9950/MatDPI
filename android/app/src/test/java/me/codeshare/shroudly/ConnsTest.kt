package me.codeshare.shroudly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/* Domain validation and system-host attribution used by the Connections UI. */
class ConnsTest {
    @Test fun aNameIsCleaned() {
        assertEquals("build.nvidia.com", Conns.clean(" Build.NVIDIA.com. "))
        assertNull(Conns.clean("bad name;rm"))
        assertNull(Conns.clean(""))
    }

    @Test fun systemNamesAreRecognized() {
        assertTrue(Conns.isSystem("github.com", null))
        assertTrue(Conns.isSystem("api.github.com", null))
        assertTrue(Conns.isSystem("dns.google", null))
        assertTrue(Conns.isSystem("custom.example", "example"))
    }

    @Test fun unrelatedNamesAreNotSystemNames() {
        assertTrue(!Conns.isSystem("notgithub.com", null))
        assertTrue(!Conns.isSystem("example.org", null))
    }
}
