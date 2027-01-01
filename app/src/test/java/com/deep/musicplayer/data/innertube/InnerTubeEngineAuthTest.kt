package com.deep.musicplayer.data.innertube

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeEngineAuthTest {

    @Test
    fun acceptsOnlyCookiesThatCanSignInnerTubeRequests() {
        assertTrue(InnerTubeEngine.hasSapisidCookie("SAPISID=test"))
        assertTrue(InnerTubeEngine.hasSapisidCookie("__Secure-3PAPISID=test"))
        assertTrue(InnerTubeEngine.hasSapisidCookie("APISID=test"))
        assertFalse(InnerTubeEngine.hasSapisidCookie("LOGIN_INFO=test"))
    }

    @Test
    fun createsAuthorizationHashFromLegacyApiSidCookie() {
        val authHeader = InnerTubeEngine.getSapisidHash("APISID=test")

        assertNotNull(authHeader)
        assertTrue(authHeader!!.matches(Regex("SAPISIDHASH \\d+_[0-9a-f]{40}")))
    }
}
