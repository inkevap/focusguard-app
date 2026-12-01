package com.focusguard.decision

import com.focusguard.model.SubAppRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadedTablesTest {

    @Test fun losIdentificadoresIncluidosVanPrimeroYNoSePierdeNinguno() {
        val bundled = mapOf("a.b" to listOf(":id/url_bar"))
        val downloaded = mapOf("a.b" to listOf(":id/nuevo", ":id/url_bar"), "c.d" to listOf(":id/barra"))
        assertEquals(mapOf("a.b" to listOf(":id/url_bar", ":id/nuevo")), DownloadedTables.mergeIds(bundled, downloaded, bundled.keys))
        assertEquals(bundled, DownloadedTables.mergeIds(bundled, emptyMap(), bundled.keys))
    }

    @Test fun loDescargadoNoCambiaUnaCategoriaIncluidaNiLaDeSusSubdominios() {
        val bundled = CategoryTable(mapOf("a.b" to "social"), mapOf("red.com" to "social"))
        val merged = bundled + CategoryTable(mapOf("a.b" to "tools", "c.d" to "video"), mapOf("red.com" to "tools", "m.red.com" to "tools", "tele.com" to "video"))
        assertEquals("social", merged.ofPackage("a.b"))
        assertEquals("video", merged.ofPackage("c.d"))
        assertEquals("social", merged.ofUrl("m.red.com"))
        assertEquals("video", merged.ofUrl("tele.com"))
    }

    @Test fun unaReglaDescargadaNoLlevaUnaSeccionIncluidaAOtraApp() {
        val bundled = listOf(SubAppRule("X_Y", "Algo", setOf("a.b"), viewIds = setOf("vista")))
        val update = bundled[0].copy(viewIds = setOf("vista_nueva"))
        val elsewhere = bundled[0].copy(packages = setOf("a.b", "com.android.settings"))
        val new = bundled[0].copy(id = "Z_W", packages = setOf("c.d"))
        assertEquals(bundled + update + new, DownloadedTables.mergeRules(bundled, listOf(update, elsewhere, new)))
    }

    @Test fun seRechazanLasFormasRaras() {
        assertTrue(DownloadedTables.isBrowserRow("com.android.chrome", ":id/url_bar"))
        assertFalse(DownloadedTables.isBrowserRow("chrome", ":id/url_bar"))
        assertFalse(DownloadedTables.isBrowserRow("com.android.chrome", "url_bar"))
        val rule = SubAppRule("X_Y", "Algo", setOf("a.b"), viewIds = setOf("vista"))
        assertTrue(DownloadedTables.isValid(rule))
        assertFalse(DownloadedTables.isValid(rule.copy(viewIds = emptySet())))
        assertFalse(DownloadedTables.isValid(rule.copy(packages = emptySet())))
        assertFalse(DownloadedTables.isCategoryRow("", "", "social"))
        assertFalse(DownloadedTables.isCategoryRow("a.b", "no es dominio", "social"))
    }
}
