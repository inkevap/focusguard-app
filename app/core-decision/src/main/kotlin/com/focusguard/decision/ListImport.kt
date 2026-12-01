package com.focusguard.decision

import com.focusguard.model.WebMatchType
import com.focusguard.model.WebRule

/**
 * B7: webs y palabras desde un texto o un CSV, una por línea (en un CSV vale la primera columna). Las líneas vacías o que empiezan por «#»
 * no cuentan. Con punto es una web, validada como las que se añaden a mano (`TABLAS_Y_ALGORITMO.md` 6); sin punto, una palabra clave.
 * shortcut: cada regla se compara una a una al mirar una dirección y los topes son por importación, no por perfil; indexarlas si hay perfiles
 * con miles de entradas.
 */
object ListImport {
    const val MAX_BYTES = 256 * 1024
    const val MAX_ENTRIES = 1_000

    sealed interface Result {
        /** Más de [MAX_BYTES]: no se importa nada. */
        data object TooBig : Result

        /** Parece un archivo binario: no se importa nada. */
        data object NotText : Result

        /**
         * [rules] son las nuevas; [duplicates], las que ya estaban o venían repetidas; [rejected], lo que no pasó la validación;
         * [leftOut], las que quedaron fuera por pasar de [MAX_ENTRIES].
         */
        data class Parsed(val rules: List<WebRule>, val duplicates: Int, val rejected: List<String>, val leftOut: Int) : Result
    }

    private val headers = setOf("web", "webs", "url", "domain", "dominio", "palabra", "palabras", "word", "keyword")
    private val shortLanguages = setOf("ko", "zh", "ja")
    private val separators = charArrayOf(',', ';', '\t')

    fun parse(text: String, existing: List<WebRule>, language: String, filter: AdultFilter): Result {
        if (text.length > MAX_BYTES || text.toByteArray().size > MAX_BYTES) return Result.TooBig
        if ('\u0000' in text) return Result.NotText
        val seen = existing.mapTo(HashSet()) { it.value.lowercase() }
        val rules = ArrayList<WebRule>()
        val rejected = ArrayList<String>()
        var duplicates = 0
        var leftOut = 0
        var first = true
        for (line in text.removePrefix("﻿").lineSequence()) {
            if (line.trim().startsWith('#')) continue
            val entry = line.trim().split(*separators).first().trim().trim('"', '\'').trim()
            if (entry.isEmpty()) continue
            val isHeader = first && entry.lowercase() in headers
            first = false
            if (isHeader) continue
            val rule = ruleFor(entry, language, filter)
            when {
                rule == null -> rejected += entry
                rule.value.lowercase() in seen -> duplicates++
                rules.size == MAX_ENTRIES -> leftOut++
                else -> {
                    seen += rule.value.lowercase()
                    rules += rule
                }
            }
        }
        return Result.Parsed(rules, duplicates, rejected, leftOut)
    }

    private fun ruleFor(entry: String, language: String, filter: AdultFilter): WebRule? {
        // U+FFFD: el archivo no estaba en UTF-8; la regla no coincidiría nunca.
        if ('�' in entry) return null
        if ('.' !in entry) {
            val word = entry.lowercase()
            val tooShort = word.length < (if (language in shortLanguages) 2 else 3)
            if (tooShort || word.any(Char::isWhitespace) || filter.blocksAlready(word)) return null
            return WebRule(word, WebMatchType.CONTAINS)
        }
        val web = (UserWebValidator.validate(entry, language, filter) as? UserWebValidator.Result.Valid)?.web ?: return null
        if (UrlNormalizer.hostOrNull(web) == null) return null
        // «Dominio» solo mira el dominio: con ruta o consulta se compara la dirección entera, o bloquearía (o permitiría) el sitio completo.
        val wholeAddress = '/' in web || '?' in web
        return WebRule(web, if (wholeAddress) WebMatchType.CONTAINS else WebMatchType.EXACT)
    }
}
