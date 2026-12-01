package com.focusguard.decision

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SafeSearchTest {

    private fun url(address: String) = SafeSearch.rewrite(address)?.url

    @Test
    fun `anade o corrige el parametro de cada buscador`() {
        assertEquals("https://google.com/search?q=Gatos&safe=active", url("google.com/search?q=Gatos"))
        assertEquals("https://www.google.com.gt/search?q=a&tbm=isch&safe=active#x", url("https://www.google.com.gt/search?q=a&safe=off&tbm=isch#x"))
        assertEquals("https://bing.com/images/search?q=a&adlt=strict", url("bing.com/images/search?q=a&adlt=off"))
        assertEquals("https://es.search.yahoo.com/search?p=a&vm=r", url("es.search.yahoo.com/search?p=a"))
        assertEquals("https://yandex.ru/search/?text=a&family=yes", url("yandex.ru/search/?text=a"))
        assertEquals("https://safe.duckduckgo.com/?q=a&ia=web", url("http://duckduckgo.com/?q=a&ia=web"))
    }

    @Test
    fun `no toca lo que ya es seguro ni lo que no es una busqueda`() {
        listOf(
            "google.com/search?q=a&safe=active", "safe.duckduckgo.com/?q=a", "google.com", "google.com/maps?q=a", "google.com/search?q=",
            "ejemplo.com/search?q=a", "google.com.ejemplo.net/search?q=a", "notgoogle.com/search?q=a", "como buscar en google.com/search?q=a",
            "ftp://google.com/search?q=a",
        ).forEach { assertNull(SafeSearch.rewrite(it), it) }
        // Un parámetro repetido con un valor flojo no cuenta como seguro.
        assertEquals("https://google.com/search?q=a&safe=active", url("google.com/search?safe=active&q=a&safe=off"))
    }

    @Test
    fun `una busqueda que pierde el parametro solo se reintenta dos veces`() {
        val limiter = SafeSearchLimiter()
        assertTrue(limiter.allow("google:a", 0))
        assertFalse(limiter.allow("google:a", 1_000))
        assertTrue(limiter.allow("google:a", 4_000))
        assertFalse(limiter.allow("google:a", 10_000))
        assertFalse(limiter.allow("google:a", 65_000))
        assertTrue(limiter.allow("google:b", 65_000))
        assertTrue(limiter.allow("google:a", 130_000))
    }
}
