package com.example

import com.example.model.CountryCatalog
import com.example.model.VpnSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun countryCatalog_containsTurboCountriesAndFlags() {
        assertTrue(CountryCatalog.ALL_COUNTRIES.size >= 30)
        val us = CountryCatalog.findByCode("US")
        assertEquals("United States", us.name)
        assertEquals("🇺🇸", us.flagEmoji)
        val de = CountryCatalog.findByCode("de")
        assertEquals("Germany", de.name)
        assertEquals("🇩🇪", de.flagEmoji)
    }

    @Test
    fun countryCatalog_infersCountryFromConfigName() {
        val sg = CountryCatalog.inferCountryFromText("singapore-wg0.conf")
        assertNotNull(sg)
        assertEquals("SG", sg?.code)

        val gb = CountryCatalog.inferCountryFromText("London WireGuard Node")
        assertNotNull(gb)
        assertEquals("GB", gb?.code)
    }

    @Test
    fun rewardPass_respectsExpiryTimestamp() {
        val now = 1_000_000L
        val inactive = VpnSettings(rewardPassExpiresAtMillis = now - 1)
        val active = VpnSettings(rewardPassExpiresAtMillis = now + 60_000L)
        assertFalse(inactive.isRewardPassActive(now))
        assertTrue(active.isRewardPassActive(now))
    }
}
