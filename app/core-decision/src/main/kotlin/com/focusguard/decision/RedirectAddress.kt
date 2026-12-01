package com.focusguard.decision

import com.focusguard.model.BlockMode
import com.focusguard.model.Profile

/** La dirección que se abre en el navegador al sacarlo de una página bloqueada (B3). Por defecto, una página en blanco. */
object RedirectAddress {
    const val BLANK = "about:blank"
    private const val MAX_LENGTH = 300
    private const val SETTLE_MS = 20_000L
    private val hostPattern = Regex("""[\p{L}\p{N}-]+(\.[\p{L}\p{N}-]+)+(:\d{1,5})?""")

    /** [raw] lista para escribirse en la barra, o null si no es una dirección web que se pueda usar. Vacía es la página en blanco. */
    fun parse(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty() || text.equals(BLANK, ignoreCase = true)) return BLANK
        // Un espacio la convierte en búsqueda; «@» y «\» sirven para que parezca una web y abra otra.
        if (text.length > MAX_LENGTH || text.any { it.isWhitespace() || it.isISOControl() || it == '@' || it == '\\' }) return null
        val scheme = if ("://" in text) text.substringBefore("://").lowercase() else "https"
        if (scheme != "http" && scheme != "https") return null
        val rest = text.substringAfter("://")
        val host = rest.takeWhile { it != '/' && it != '?' && it != '#' }
        return if (hostPattern.matches(host)) "$scheme://$rest" else null
    }

    /**
     * Por qué no se puede usar [address] (ya pasada por [parse]), o null si vale: nunca una web para adultos (aunque su filtro esté
     * apagado) ni algo que esté en la lista de bloqueo de un perfil, encendido o no.
     */
    fun rejection(address: String, adult: AdultFilter, profiles: List<Profile>, categories: CategoryTable = CategoryTable.EMPTY): String? {
        if (address == BLANK) return null
        if (adult.checkUrl(address) != null) return "Esa dirección es de contenido adulto."
        val category = categories.ofUrl(address)
        val listed = profiles.any { profile ->
            profile.mode == BlockMode.BLOCK && (WebMatcher.firstMatch(profile.webs, address) != null || (category != null && category in profile.categories))
        }
        return if (listed) "Esa dirección está en la lista de bloqueo de un perfil." else null
    }

    /**
     * ¿Se escribió la elegida hace tan poco ([sinceMs]) que lo que se bloquee ahora aún se le puede achacar?
     * shortcut: un plazo fijo; una página que tarde más en enseñar su texto se reconoce solo por el dominio en [blockedAgain].
     */
    fun justSent(sinceMs: Long?): Boolean = sinceMs != null && sinceMs < SETTLE_MS

    /**
     * ¿Hay que cambiar por una en blanco lo que se acaba de bloquear porque es la dirección elegida? Lo es si se acaba de escribir o si
     * la barra ([url]) está en su dominio.
     * shortcut: solo se compara el dominio porque la barra no siempre enseña la dirección entera; otra página bloqueada del mismo sitio
     * también acaba en blanco.
     */
    fun blockedAgain(saved: String, url: String?, sinceMs: Long?): Boolean {
        val address = parse(saved)?.takeIf { it != BLANK } ?: return false
        return justSent(sinceMs) || (url != null && UrlNormalizer.host(url) == UrlNormalizer.host(address))
    }

    /**
     * La que se escribe de verdad: la guardada solo si sigue valiendo y ahora mismo no se bloquearía ([blockedNow]); si no, en blanco.
     * shortcut: no se siguen las redirecciones de la web de destino (la dirección a la que lleve se decide como cualquier otra), basta mientras la elija el propio usuario.
     */
    fun effective(saved: String, adult: AdultFilter, profiles: List<Profile>, categories: CategoryTable, blockedNow: (String) -> Boolean): String {
        val address = parse(saved)?.takeIf { it != BLANK } ?: return BLANK
        return if (rejection(address, adult, profiles, categories) == null && !blockedNow(address)) address else BLANK
    }
}
