package com.focusguard.decision

import com.focusguard.model.WebMatchType
import com.focusguard.model.WebRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ListImportTest {
    private val filter = AdultFilter(domains = listOf("prohibido.com"), words = emptyList())
    private fun parse(text: String, existing: List<WebRule> = emptyList(), language: String = "es") =
        ListImport.parse(text, existing, language, filter)

    private fun parsed(text: String, existing: List<WebRule> = emptyList()) = assertIs<ListImport.Result.Parsed>(parse(text, existing))

    @Test fun websYPalabrasDeUnCsvConCabecera() {
        val result = parsed("﻿web,nota\r\n\"https://www.Reddit.com/\",foros\r\n\r\n# comentario\r\napuestas;x\r\nyoutube.com/shorts\r\n")
        assertEquals(
            listOf(
                WebRule("reddit.com", WebMatchType.EXACT),
                WebRule("apuestas", WebMatchType.CONTAINS),
                WebRule("youtube.com/shorts", WebMatchType.CONTAINS),
            ),
            result.rules,
        )
        assertEquals(emptyList(), result.rejected)
    }

    @Test fun lasRepetidasSeCuentanYNoSeAnaden() {
        val result = parsed("Reddit.com\nx.com\nhttp://x.com", existing = listOf(WebRule("REDDIT.COM")))
        assertEquals(listOf(WebRule("x.com")), result.rules)
        assertEquals(2, result.duplicates)
    }

    @Test fun seRechazaLoQueNoPasaLaValidacion() {
        val result = parsed("ab\ndos palabras\n.com\nprohibido.com\nrar�o")
        assertEquals(emptyList(), result.rules)
        assertEquals(listOf("ab", "dos palabras", ".com", "prohibido.com", "rar�o"), result.rejected)
    }

    @Test fun enCoreanoChinoOJaponesBastanDosCaracteres() {
        assertEquals(1, assertIs<ListImport.Result.Parsed>(parse("赌博", language = "zh")).rules.size)
    }

    @Test fun hayTopeDeEntradasYDeTamano() {
        val many = parsed((1..ListImport.MAX_ENTRIES + 3).joinToString("\n") { "web$it.com" })
        assertEquals(ListImport.MAX_ENTRIES, many.rules.size)
        assertEquals(3, many.leftOut)
        assertEquals(ListImport.Result.TooBig, parse("a".repeat(ListImport.MAX_BYTES + 1)))
        assertEquals(ListImport.Result.NotText, parse("PK\u0000\u0001"))
    }
}
