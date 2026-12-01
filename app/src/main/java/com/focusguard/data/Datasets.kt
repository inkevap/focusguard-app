package com.focusguard.data

import android.content.Context
import com.focusguard.decision.CategoryTable
import com.focusguard.decision.DownloadedTables
import com.focusguard.model.SubAppRule
import com.focusguard.server.ApiError
import com.focusguard.server.ApiResult
import com.focusguard.server.ServerApi
import com.focusguard.service.BrowserTable
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Un documento del servidor tal como llega; [content] es null si no cambió desde la versión que se pidió. */
data class Dataset(val version: Long, val content: String?)

/** Los identificadores de vistas descargados (`GET /selectors`). */
data class Selectors(val addressBarIds: Map<String, List<String>>, val incognitoIds: Map<String, List<String>>, val subApps: List<SubAppRule>)

/** Lee los documentos del servidor. Devuelve null si está vacío o algo no tiene la forma esperada: entonces no se usa nada de él. */
object DatasetParser {
    fun selectors(content: String): Selectors? = runCatching {
        val json = JSONObject(content)
        val browsers = browserIds(json.getJSONArray("browsers")) ?: return null
        val incognito = browserIds(json.getJSONArray("incognito")) ?: return null
        val subApps = SubAppCatalog.parse(json.getJSONArray("subapps")).rules
        if (subApps.isEmpty() || !subApps.all(DownloadedTables::isValid)) return null
        Selectors(browsers, incognito, subApps)
    }.getOrNull()

    private fun browserIds(array: JSONArray): Map<String, List<String>>? {
        val ids = BrowserTable.parseIds(array)
        val valid = ids.all { (pkg, views) -> DownloadedTables.isPackage(pkg) && views.all { DownloadedTables.isBrowserRow(pkg, it) } }
        return ids.takeIf { valid && it.values.any(List<String>::isNotEmpty) }
    }

    fun categories(content: String): CategoryTable? = runCatching {
        val array = JSONArray(content)
        val lines = (0 until array.length()).map {
            val item = array.getJSONObject(it)
            val row = listOf(item.getString("package"), item.getString("domain"), item.getString("category"))
            if (!DownloadedTables.isCategoryRow(row[0], row[1], row[2])) return null
            row.joinToString(",")
        }
        if (lines.none { !it.endsWith(",none") }) return null
        CategoryCatalog.parse(lines.joinToString("\n"))
    }.getOrNull()
}

/** Los documentos descargados, un archivo por cada uno. Se escribe en un temporal y se renombra: nunca queda uno a medias. */
class DatasetStore(private val dir: File) {
    class Stored(val version: Long, val server: String, val content: String)

    private fun file(name: String) = File(dir, "$name.json")

    fun read(name: String): Stored? = runCatching {
        val json = JSONObject(file(name).readText())
        Stored(json.getLong("version"), json.getString("server"), json.getString("content"))
    }.getOrNull()

    fun write(name: String, stored: Stored) {
        dir.mkdirs()
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(JSONObject().put("version", stored.version).put("server", stored.server).put("content", stored.content).toString())
        Files.move(tmp.toPath(), file(name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    fun selectors(): Selectors? = read(SELECTORS)?.let { DatasetParser.selectors(it.content) }

    fun categories(): CategoryTable? = read(CATEGORIES)?.let { DatasetParser.categories(it.content) }

    companion object {
        const val SELECTORS = "selectors"
        const val CATEGORIES = "categories"

        fun of(context: Context) = DatasetStore(File(context.filesDir, "datasets"))
    }
}

/**
 * Descarga los identificadores de vistas y las categorías. Lo que no vale se ignora y se sigue con lo que hubiera; las tablas del APK están
 * siempre debajo ([DownloadedTables]).
 * shortcut: el APK no lleva versión de sus tablas, así que no se puede saber si lo descargado es más viejo que lo incluido; como solo añade,
 * no quita nada. Comparar si el formato llega a traerla.
 */
class DatasetRepository(private val api: ServerApi, private val store: DatasetStore) {
    private val lock = Mutex()
    private val _revision = MutableStateFlow(0)

    /** Cambia cuando llega algo nuevo. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    suspend fun sync(): ApiResult<Unit> = withContext(Dispatchers.IO) {
        lock.withLock {
            val server = api.serverUrl ?: return@withLock ApiResult.Failure(ApiError.NotConfigured)
            var failure: ApiResult.Failure? = null
            for (name in listOf(DatasetStore.SELECTORS, DatasetStore.CATEGORIES)) {
                // La versión es de cada servidor: la guardada de otro no sirve para preguntar.
                val since = store.read(name)?.takeIf { it.server == server }?.version ?: 0
                when (val result = api.dataset(name, since)) {
                    is ApiResult.Ok -> {
                        val (version, content) = result.value
                        // Versión 0: el servidor aún no ha publicado nada.
                        if (content == null || version <= 0 || !accepts(name, content)) continue
                        runCatching { store.write(name, DatasetStore.Stored(version, server, content)) }
                            .onSuccess { _revision.update { it + 1 } }
                            .onFailure { failure = ApiResult.Failure(ApiError.Unexpected) }
                    }
                    is ApiResult.Failure -> failure = result
                }
            }
            failure ?: ApiResult.Ok(Unit)
        }
    }

    private fun accepts(name: String, content: String) =
        if (name == DatasetStore.SELECTORS) DatasetParser.selectors(content) != null else DatasetParser.categories(content) != null
}
