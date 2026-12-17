package com.example

import com.example.model.ProviderType
import com.example.model.VpnProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnConfigUnitTest {

    @Test
    fun `toWireGuardText formats full dual-stack config`() {
        val profile = VpnProfile(
            id = "test-1",
            name = "Test WARP",
            providerType = ProviderType.WARP_AUTO,
            privateKey = "PRIVKEYBASE64=",
            publicKey = "PUBKEYBASE64=",
            addresses = "172.16.0.2/32, 2606:4700:110::1/128",
            dnsServers = "1.1.1.1, 1.0.0.1",
            mtu = 1280,
            peerPublicKey = "PEERKEYBASE64=",
            endpoint = "162.159.192.1:2408",
            allowedIps = "0.0.0.0/0, ::/0",
            persistentKeepalive = 25
        )

        val conf = profile.toWireGuardText()
        assertTrue(conf.contains("PrivateKey = PRIVKEYBASE64="))
        assertTrue(conf.contains("Address = 172.16.0.2/32, 2606:4700:110::1/128"))
        assertTrue(conf.contains("AllowedIPs = 0.0.0.0/0, ::/0"))
        assertTrue(conf.contains("PersistentKeepalive = 25"))
    }

    @Test
    fun `toWireGuardText filters IPv6 when disabled and applies DNS override`() {
        val profile = VpnProfile(
            id = "test-2",
            name = "Test IPv4",
            providerType = ProviderType.CUSTOM_WIREGUARD,
            privateKey = "PRIVKEYBASE64=",
            publicKey = "PUBKEYBASE64=",
            addresses = "10.0.0.2/32, fd00::2/128",
            dnsServers = "1.1.1.1",
            mtu = 1420,
            peerPublicKey = "PEERKEYBASE64=",
            endpoint = "203.0.113.5:51820",
            allowedIps = "0.0.0.0/0, ::/0",
            persistentKeepalive = 25
        )

        val conf = profile.toWireGuardText(
            dnsOverride = "9.9.9.9",
            mtuOverride = 1280,
            ipv6Enabled = false
        )
        assertTrue(conf.contains("Address = 10.0.0.2/32"))
        assertFalse(conf.contains("fd00::2/128"))
        assertTrue(conf.contains("DNS = 9.9.9.9"))
        assertTrue(conf.contains("MTU = 1280"))
        assertTrue(conf.contains("AllowedIPs = 0.0.0.0/0"))
        assertFalse(conf.contains("::/0"))
    }
}
