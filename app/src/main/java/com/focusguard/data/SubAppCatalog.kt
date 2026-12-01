package com.focusguard.data

import android.content.Context
import com.focusguard.decision.DownloadedTables
import com.focusguard.decision.SubAppDetector
import com.focusguard.model.SubAppRule
import org.json.JSONArray
import org.json.JSONObject

/** Tabla de secciones dentro de apps: la de `assets/subapps.json` (de `data/seed/`) más lo que se haya descargado del servidor. */
class SubAppCatalog(private val all: List<SubAppRule>) {

    /** Una por sección, para elegirlas; la incluida manda sobre la descargada con el mismo identificador. */
    val rules: List<SubAppRule> = all.distinctBy { it.id }

    val detector = SubAppDetector(all)

    companion object {
        fun fromAssets(context: Context): SubAppCatalog {
            val json = context.assets.open("subapps.json").bufferedReader().use { it.readText() }
            return parse(JSONArray(json))
        }

        /** La del APK más lo descargado; si falta o no vale, solo la del APK. */
        fun load(context: Context): SubAppCatalog {
            val catalog = fromAssets(context)
            val downloaded = DatasetStore.of(context).selectors() ?: return catalog
            return SubAppCatalog(DownloadedTables.mergeRules(catalog.all, downloaded.subApps))
        }

        internal fun parse(array: JSONArray) = SubAppCatalog(
            (0 until array.length()).map { rule(array.getJSONObject(it)) },
        )

        private fun rule(item: JSONObject) = SubAppRule(
            id = item.getString("id"),
            label = item.getString("label"),
            packages = item.stringSet("packages"),
            viewIds = item.stringSet("viewIds"),
            activity = item.optString("activity").takeIf { it.isNotEmpty() },
            texts = item.stringSet("texts"),
        )
    }
}
