package com.focusguard.data

import com.focusguard.server.FakeTransport
import com.focusguard.server.MemoryAccountStore
import com.focusguard.server.ServerApi
import com.focusguard.server.json
import com.focusguard.service.BrowserTable
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class DatasetsTest {
    @get:Rule val folder = TemporaryFolder()

    private fun seed(name: String) = File("../data/seed/$name").readText()

    private val selectors = JSONObject()
        .put("browsers", JSONArray(seed("browser_view_ids.json")))
        .put("incognito", JSONArray(seed("incognito_view_ids.json")))
        .put("subapps", JSONArray(seed("subapps.json")))
        .toString()

    /** Como `parseCategories` del servidor. */
    private val categories = JSONArray(
        seed("apps_webs_categories.csv").lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val parts = line.split(',')
            JSONObject().put("package", parts[0]).put("domain", parts[1]).put("category", parts[2])
        },
    ).toString()

    @Test fun lasTablasDeSemillaComoLasSirveElServidorSeAceptan() {
        val read = assertNotNull(DatasetParser.selectors(selectors))
        assertTrue("com.android.chrome" in read.addressBarIds)
        assertNotNull(DatasetParser.categories(categories))
    }

    @Test fun loVacioOMalFormadoSeRechazaEntero() {
        listOf("{}", "[]", "no es json", """{"browsers":[],"incognito":[],"subapps":[]}""").forEach { assertNull(DatasetParser.selectors(it), it) }
        assertNull(DatasetParser.selectors(JSONObject(selectors).put("browsers", JSONArray("""[{"packageName":"x","viewId":"y"}]""")).toString()))
        listOf("[]", "{}", """[{"package":"a.b"}]""", """[{"package":"a.b","domain":"","category":"none"}]""")
            .forEach { assertNull(DatasetParser.categories(it), it) }
    }

    @Test fun unPaqueteNuevoDeLoDescargadoNoPasaASerNavegador() {
        val table = BrowserTable(mapOf("a.incluido" to listOf(":id/url")))
            .plus(mapOf("b.nuevo" to listOf(":id/barra")), mapOf("a.incluido" to listOf(":id/privado")))
        assertFalse(table.isBrowser("b.nuevo"))
        assertEquals(emptyList(), table.addressBarViewIds("b.nuevo"))
        assertEquals(listOf("a.incluido:id/privado"), table.incognitoViewIds("a.incluido"))
    }

    @Test fun seGuardaLoValidoYUnDatoMaloNoPisaElAnterior() = runBlocking {
        var bad = false
        val asked = mutableListOf<String>()
        val transport = FakeTransport { r ->
            asked += r.url
            val content = if (r.url.contains("/selectors")) selectors else categories
            json(200, if (bad) """{"version":9,"content":{}}""" else """{"version":3,"content":$content}""")
        }
        val store = DatasetStore(folder.root)
        val repository = DatasetRepository(ServerApi(transport, { "https://fg.test" }, MemoryAccountStore()), store)
        repository.sync()
        assertNotNull(store.selectors())
        assertEquals(2, repository.revision.value)
        bad = true
        repository.sync()
        assertTrue(asked.last().endsWith("/categories?since=3"))
        assertNotNull(store.selectors())
        assertNotNull(store.categories())
        assertEquals(2, repository.revision.value)
    }
}
