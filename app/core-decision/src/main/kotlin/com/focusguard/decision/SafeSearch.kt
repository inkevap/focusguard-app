package com.focusguard.decision

/**
 * Búsqueda segura sin VPN (B9, TABLAS_Y_ALGORITMO 6): la dirección de una búsqueda sin su parámetro seguro, reescrita con él.
 * YouTube no tiene parámetro en la dirección: solo se puede forzar por DNS.
 */
object SafeSearch {

    /** [url] es la dirección que hay que abrir; [key] identifica la búsqueda (buscador y texto) para no repetir sin fin. */
    data class Rewrite(val url: String, val key: String)

    private class Engine(val name: String, val host: Regex, val paths: Regex, val query: String, val param: Pair<String, String>?)

    private const val DUCK_SAFE_HOST = "safe.duckduckgo.com"

    private val engines = listOf(
        Engine("google", Regex("""(www\.)?google(\.[a-z]{2,3}){1,2}"""), Regex("/search"), "q", "safe" to "active"),
        Engine("bing", Regex("""(www\.|cn\.)?bing\.com"""), Regex("(/images|/videos)?/search"), "q", "adlt" to "strict"),
        Engine("yahoo", Regex("""([a-z]{2}\.)?search\.yahoo\.com"""), Regex("/search(;.*)?"), "p", "vm" to "r"),
        Engine("yandex", Regex("""(www\.)?(yandex(\.[a-z]{2,3}){1,2}|ya\.ru)"""), Regex("/search/?(touch/?)?"), "text", "family" to "yes"),
        // DuckDuckGo no lleva parámetro: se cambia al dominio que solo busca en modo seguro.
        Engine("duckduckgo", Regex("""((www|html|lite|start)\.)?duckduckgo\.com"""), Regex(".*"), "q", null),
    )

    /** La reescritura que le falta a [address] (lo que muestra la barra, con o sin protocolo), o null si no hace falta ninguna. */
    fun rewrite(address: String): Rewrite? {
        val text = address.trim()
        // Con espacios es algo a medio escribir o los términos solos, no una dirección.
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        val beforeQuery = text.substringBefore('?')
        if ("://" in beforeQuery && !beforeQuery.startsWith("http://", ignoreCase = true) && !beforeQuery.startsWith("https://", ignoreCase = true)) return null
        val rest = if ("://" in beforeQuery) text.substringAfter("://") else text
        val fragment = rest.indexOf('#').let { if (it < 0) "" else rest.substring(it) }
        val main = rest.removeSuffix(fragment)
        val authority = main.takeWhile { it != '/' && it != '?' }
        val path = main.substring(authority.length).substringBefore('?').ifEmpty { "/" }
        val params = main.substringAfter('?', "").split('&').filter { it.isNotEmpty() }
        val host = authority.lowercase()
        val engine = engines.firstOrNull { it.host.matches(host) && it.paths.matches(path) } ?: return null
        val term = params.firstOrNull { it.substringBefore('=') == engine.query }?.substringAfter('=', "")?.takeIf { it.isNotEmpty() } ?: return null

        val safe = engine.param
        val newParams = if (safe == null) {
            params
        } else {
            val (name, value) = safe
            val present = params.filter { it.substringBefore('=') == name }
            // Si está repetido, vale el que elija el buscador: todos tienen que decir lo mismo.
            if (present.isNotEmpty() && present.all { it.substringAfter('=', "").equals(value, ignoreCase = true) }) return null
            params.filter { it.substringBefore('=') != name } + "$name=$value"
        }
        val newHost = if (safe == null) DUCK_SAFE_HOST else authority
        val key = "${engine.name}:${term.lowercase().replace("%20", "+")}"
        return Rewrite("https://$newHost$path?${newParams.joinToString("&")}$fragment", key)
    }
}

/**
 * Frena la reescritura si el navegador o la web quitan el parámetro: cada búsqueda se reescribe pocas veces y separadas, y la cuenta
 * solo se olvida cuando lleva un rato sin verse.
 */
class SafeSearchLimiter(private val maxAttempts: Int = 2, private val gapMs: Long = 3_000, private val forgetMs: Long = 60_000) {
    private class Attempts(var count: Int, var lastTryMs: Long, var lastSeenMs: Long)

    private val searches = HashMap<String, Attempts>()

    /** ¿Se puede reescribir ahora la búsqueda [key]? Cada «sí» cuenta como un intento. */
    fun allow(key: String, nowMs: Long): Boolean {
        searches.values.removeAll { nowMs - it.lastSeenMs >= forgetMs }
        val attempts = searches[key]
        if (attempts == null) {
            searches[key] = Attempts(1, nowMs, nowMs)
            return true
        }
        attempts.lastSeenMs = nowMs
        if (attempts.count >= maxAttempts || nowMs - attempts.lastTryMs < gapMs) return false
        attempts.count++
        attempts.lastTryMs = nowMs
        return true
    }
}
