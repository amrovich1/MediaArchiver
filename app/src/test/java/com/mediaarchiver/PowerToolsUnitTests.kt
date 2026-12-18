package com.mediaarchiver

import com.mediaarchiver.domain.AutomationRecipesEngine
import com.mediaarchiver.domain.AutomationRule
import com.mediaarchiver.security.VaultPinUnlockOutcome
import com.mediaarchiver.security.VaultSecurityPlus
import com.mediaarchiver.transfer.LanQrHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerToolsUnitTests {

    @Test
    fun automationRecipes_roundTripsAndMatchesDomainCaseInsensitive() {
        val rules = listOf(
            AutomationRule(
                id = "r1",
                name = "Disabled",
                domainContains = "github.com",
                targetSubfolder = "Ignored",
                wifiOnly = false,
                enabled = false
            ),
            AutomationRule(
                id = "r2",
                name = "GitHub Releases",
                domainContains = "GitHub.com",
                targetSubfolder = "DevBuilds",
                wifiOnly = true,
                enabled = true
            )
        )
        val encoded = AutomationRecipesEngine.encodeRules(rules)
        val decoded = AutomationRecipesEngine.decodeRules(encoded)
        assertEquals(rules, decoded)

        val matched = AutomationRecipesEngine.evaluate("https://GITHUB.com/amrovich1/MediaArchiver/releases", decoded)
        assertNotNull(matched)
        assertEquals("GitHub Releases", matched!!.ruleName)
        assertEquals("DevBuilds", matched.targetSubfolder)
        assertTrue(matched.forceWifiOnly)

        val unmatched = AutomationRecipesEngine.evaluate("https://example.org/file.mp4", decoded)
        assertNull(unmatched)
    }

    @Test
    fun vaultPin_distinguishesPrimaryDecoyAndInvalid() {
        val salt = VaultSecurityPlus.generateSaltB64()
        val realHash = VaultSecurityPlus.hashPin("2468", salt)
        val decoyHash = VaultSecurityPlus.hashPin("0000", salt)
        assertNotEquals(realHash, decoyHash)

        assertEquals(
            VaultPinUnlockOutcome.REAL_VAULT,
            VaultSecurityPlus.verifyPinAgainstHashes("2468", salt, realHash, decoyHash)
        )
        assertEquals(
            VaultPinUnlockOutcome.DECOY_EMPTY_VAULT,
            VaultSecurityPlus.verifyPinAgainstHashes("0000", salt, realHash, decoyHash)
        )
        assertEquals(
            VaultPinUnlockOutcome.INVALID_PIN,
            VaultSecurityPlus.verifyPinAgainstHashes("9999", salt, realHash, decoyHash)
        )
        assertEquals(
            VaultPinUnlockOutcome.NOT_CONFIGURED,
            VaultSecurityPlus.verifyPinAgainstHashes("2468", salt, "", "")
        )
    }

    @Test
    fun lanQrHelper_findsValidIpv4OrLoopbackFallback() {
        val ip = LanQrHelper.findLocalIpv4Address()
        assertTrue(ip.isNotBlank())
        assertTrue(ip.contains('.'))
    }
}
