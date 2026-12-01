package com.focusguard.decision

import com.focusguard.model.BlockMode
import com.focusguard.model.Profile
import com.focusguard.model.WebRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RedirectAddressTest {

    private val adult = AdultFilter(domains = listOf("adultos.example"), words = emptyList())
    private val profiles = listOf(
        Profile(1, "Redes", "", enabled = false, webs = listOf(WebRule("red.example"))),
        Profile(2, "Solo trabajo", "", mode = BlockMode.ALLOW_ONLY, webs = listOf(WebRule("trabajo.example"))),
    )

    private fun effective(saved: String, blockedNow: Boolean = false) =
        RedirectAddress.effective(saved, adult, profiles, CategoryTable.EMPTY) { blockedNow }

    @Test
    fun `solo acepta paginas web y completa https`() {
        assertEquals("about:blank", RedirectAddress.parse("  "))
        assertEquals("https://wikipedia.org/wiki/Calma", RedirectAddress.parse("wikipedia.org/wiki/Calma"))
        assertEquals("http://192.168.1.1:8080", RedirectAddress.parse("HTTP://192.168.1.1:8080"))
        listOf("javascript:alert(1)", "file:///sdcard/a.html", "chrome://flags", "dos palabras", "calma", "https://bueno.example@malo.example", "https://")
            .forEach { assertNull(RedirectAddress.parse(it), it) }
    }

    @Test
    fun `no vale una web adulta ni una de la lista de bloqueo`() {
        assertNotNull(RedirectAddress.rejection("https://adultos.example/x", adult, profiles))
        assertNotNull(RedirectAddress.rejection("https://m.red.example", adult, profiles))
        assertNull(RedirectAddress.rejection("https://trabajo.example", adult, profiles))
    }

    @Test
    fun `si la elegida acaba bloqueada toca la pagina en blanco`() {
        val saved = "wikipedia.org/wiki/Calma"
        assertTrue(RedirectAddress.blockedAgain(saved, null, 2_000))
        // Mucho después (o tras reiniciar el servicio) se reconoce por el dominio que enseña la barra.
        assertTrue(RedirectAddress.blockedAgain(saved, "www.wikipedia.org", null))
        assertTrue(RedirectAddress.blockedAgain(saved, "https://wikipedia.org/wiki/Calma", 600_000))
        assertFalse(RedirectAddress.blockedAgain(saved, "otra.example", 600_000))
        assertFalse(RedirectAddress.blockedAgain(saved, null, null))
        // Sin dirección elegida no cambia nada.
        assertFalse(RedirectAddress.blockedAgain("", "about:blank", 2_000))
        assertTrue(RedirectAddress.justSent(0))
        assertFalse(RedirectAddress.justSent(20_000))
        assertFalse(RedirectAddress.justSent(null))
    }

    @Test
    fun `al usarla vuelve a la pagina en blanco si ya no vale`() {
        assertEquals("https://wikipedia.org", effective("wikipedia.org"))
        assertEquals("about:blank", effective("wikipedia.org", blockedNow = true))
        assertEquals("about:blank", effective("red.example"))
        assertEquals("about:blank", effective("no es una direccion"))
    }
}
