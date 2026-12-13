package fi.jspit.stockcounter.suite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PkceTest {
    @Test
    fun `the challenge is the S256 example of RFC 7636`() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }

    @Test
    fun `verifiers are random, URL-safe and of the allowed length`() {
        val a = Pkce.verifier()
        val b = Pkce.verifier()
        assertNotEquals(a, b)
        assertEquals(43, a.length)
        assertTrue(a.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test
    fun `addresses are HTTPS only and kept without a trailing slash`() {
        assertEquals("https://equipment.example.com", Addresses.normalize(" https://equipment.example.com/ "))
        assertEquals("https://equipment.example.com", Addresses.normalize("equipment.example.com"))
        assertEquals("https://auth.example.com/realms/jsp-suite", Addresses.normalize("https://auth.example.com/realms/jsp-suite/"))
        assertNull(Addresses.normalize("http://equipment.example.com"))
        assertNull(Addresses.normalize("https://equipment.example.com/?a=1"))
        assertNull(Addresses.normalize("https://user@equipment.example.com"))
        assertNull(Addresses.normalize("equipment example"))
        assertNull(Addresses.normalize(""))
    }
}

class EquipmentIndexTest {
    private val light = "6f1c5d2a-0b7e-4c1f-9a51-3d2e8b7c4a10"
    private val stand = "0d3a8f61-2c4b-4e7a-8f90-1b2c3d4e5f60"
    private val index = EquipmentIndex(
        listOf(
            light to listOf("$CHECKOUT/equipment/$light", "DEMO-TL-01"),
            stand to listOf("$CHECKOUT/equipment/$stand", "DEMO-ST-01"),
        ),
    )

    @Test
    fun `a QR label's address finds its item`() {
        assertEquals(light, index.find("$CHECKOUT/equipment/$light"))
    }

    @Test
    fun `the asset tag finds the item without regard to case`() {
        assertEquals(stand, index.find(" demo-st-01 "))
    }

    @Test
    fun `a label printed under another address of the register still matches`() {
        assertEquals(light, index.find("https://old.example.com/equipment/${light.uppercase()}/"))
        assertEquals(stand, index.find("https://equipment.example.com/equipment/$stand?from=label"))
    }

    @Test
    fun `other codes match nothing`() {
        assertNull(index.find("https://equipment.example.com/equipment/11111111-2222-3333-4444-555555555555"))
        assertNull(index.find("4006381333931"))
        assertNull(index.find(""))
    }
}
