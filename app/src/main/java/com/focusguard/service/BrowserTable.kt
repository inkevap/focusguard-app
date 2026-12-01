package com.focusguard.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.focusguard.data.DatasetStore
import com.focusguard.decision.DownloadedTables
import org.json.JSONArray

/**
 * Tabla navegador → identificador de la barra de direcciones: la de `assets/browser_view_ids.json` (de `data/seed/`) más lo que se haya
 * descargado del servidor.
 */
class BrowserTable(private val addressBarIds: Map<String, List<String>>, private val incognitoIds: Map<String, List<String>> = emptyMap()) {

    fun isBrowser(packageName: String) = packageName in addressBarIds

    /** Con los identificadores descargados detrás de los que ya había; no añade navegadores. */
    fun plus(addressBar: Map<String, List<String>>, incognito: Map<String, List<String>>) = BrowserTable(
        DownloadedTables.mergeIds(addressBarIds, addressBar, addressBarIds.keys),
        DownloadedTables.mergeIds(incognitoIds, incognito, addressBarIds.keys),
    )

    /**
     * Identificadores completos (`paquete:id/nombre`) de la barra de direcciones, en el orden de la tabla. Un navegador puede tener varios
     * (Chrome: `url_bar` en sus pestañas y `origin` en las pestañas personalizadas); quien lee prueba uno tras otro.
     */
    fun addressBarViewIds(packageName: String): List<String> = addressBarIds[packageName].orEmpty().map { packageName + it }

    /** Identificadores completos de la insignia de incógnito del navegador; vacío si no se conoce ninguno. */
    fun incognitoViewIds(packageName: String): List<String> = incognitoIds[packageName].orEmpty().map { packageName + it }

    companion object {
        fun fromAssets(context: Context) = BrowserTable(readIds(context, "browser_view_ids.json"), readIds(context, "incognito_view_ids.json"))

        /** La del APK más lo descargado; si falta o no vale, solo la del APK. */
        fun load(context: Context): BrowserTable {
            val table = fromAssets(context)
            val downloaded = DatasetStore.of(context).selectors() ?: return table
            return table.plus(downloaded.addressBarIds, downloaded.incognitoIds)
        }

        private fun readIds(context: Context, asset: String) =
            parseIds(JSONArray(context.assets.open(asset).bufferedReader().use { it.readText() }))

        /** Cada paquete se queda con **todos** sus identificadores de vista (antes una fila repetida pisaba a la anterior: Chrome se quedaba con `origin`). */
        internal fun parseIds(array: JSONArray): Map<String, List<String>> {
            val result = LinkedHashMap<String, MutableList<String>>()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val ids = result.getOrPut(item.getString("packageName")) { mutableListOf() }
                // Las filas que no son un id de vista (una etiqueta de Compose) no se pueden buscar así; el paquete sigue contando como navegador.
                if (item.optString("detectionMethod", "VIEW_ID") == "VIEW_ID") ids += item.getString("viewId")
            }
            return result
        }
    }
}

/**
 * ¿Abre [packageName] una dirección web cualquiera? Con un dominio que ninguna app reclama como suyo solo contestan los navegadores,
 * no las apps que abren los enlaces de su propia web.
 */
fun PackageManager.isWebBrowser(packageName: String): Boolean = queryIntentActivities(
    Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com/")).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(packageName),
    PackageManager.MATCH_ALL,
).isNotEmpty()
