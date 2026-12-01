package com.focusguard.decision

import com.focusguard.model.SubAppRule

/**
 * Cómo se juntan las tablas que trae el APK con las descargadas del servidor. Lo descargado solo **añade**: nunca quita ni cambia una entrada
 * incluida, así que un dato malo (o un servidor ajeno) no puede dejar la app sin bloquear.
 */
object DownloadedTables {
    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    // Delante de «:id/» puede ir el resto del nombre del paquete del recurso (`.InAppBrowser:id/…`).
    private val BAR_ID = Regex("^[A-Za-z0-9_.]*:id/[A-Za-z0-9_.]+$")
    private val VIEW_NAME = Regex("^[A-Za-z0-9_.]+$")
    private val CLASS_NAME = Regex("^[A-Za-z0-9_.$]+$")
    private val RULE_ID = Regex("^[A-Z0-9_]{2,60}$")
    private val DOMAIN = Regex("^([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z0-9-]{2,}$")
    private val CATEGORY = Regex("^[a-z_]{2,40}$")

    fun isPackage(value: String) = PACKAGE.matches(value)

    /** Una fila de la tabla de navegadores: `paquete` y `:id/nombre`. */
    fun isBrowserRow(packageName: String, viewId: String) = isPackage(packageName) && BAR_ID.matches(viewId)

    /** Una sección dentro de apps se tiene que poder reconocer: por identificadores de vista o por actividad. */
    fun isValid(rule: SubAppRule) = RULE_ID.matches(rule.id) && rule.label.isNotBlank() &&
        rule.packages.isNotEmpty() && rule.packages.all(::isPackage) &&
        rule.viewIds.all(VIEW_NAME::matches) && rule.activity?.let(CLASS_NAME::matches) != false &&
        rule.texts.none(String::isBlank) && (rule.viewIds.isNotEmpty() || rule.activity != null)

    /** Una fila de categorías: paquete o dominio (o los dos) y su categoría. */
    fun isCategoryRow(packageName: String, domain: String, category: String) =
        (packageName.isNotEmpty() || domain.isNotEmpty()) && (packageName.isEmpty() || isPackage(packageName)) &&
            (domain.isEmpty() || DOMAIN.matches(domain)) && CATEGORY.matches(category)

    /**
     * Los identificadores de cada navegador: primero los incluidos, en su orden, y detrás los descargados que falten. Solo para [browsers],
     * los que trae el APK.
     * shortcut: un navegador nuevo del servidor se ignora, porque tratarlo como navegador dejaría ver en «permitir solo» una app que hoy se
     * bloquea entera; admitirlo cuando la decisión lo mire también como app corriente (o el documento venga firmado).
     */
    fun mergeIds(bundled: Map<String, List<String>>, downloaded: Map<String, List<String>>, browsers: Set<String>): Map<String, List<String>> =
        (bundled.keys + downloaded.keys.filter { it in browsers }).associateWith { (bundled[it].orEmpty() + downloaded[it].orEmpty()).distinct() }

    /** Una regla descargada con el id de una incluida solo puede mirar en las apps de esa sección: si no, podría bloquear otra distinta. */
    fun mergeRules(bundled: List<SubAppRule>, downloaded: List<SubAppRule>): List<SubAppRule> {
        val known = bundled.groupBy { it.id }.mapValues { (_, rules) -> rules.flatMap { it.packages }.toSet() }
        return (bundled + downloaded.filter { rule -> known[rule.id]?.containsAll(rule.packages) != false }).distinct()
    }
}
