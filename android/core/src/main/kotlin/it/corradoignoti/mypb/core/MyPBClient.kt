package it.corradoignoti.mypb.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Failures of [MyPBClient], with the Italian message shown to the user. */
sealed class MyPBException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** Station id not found (404 on /gestore). */
    class NotFound : MyPBException("Impianto non trovato.")

    /** The API rejected the request; message comes from `{"error": ...}`. */
    class BadRequest(val apiMessage: String) : MyPBException(apiMessage)

    /** Any other non-2xx status. */
    class Server(val status: Int) : MyPBException("Il server ha risposto con un errore ($status).")

    /** Response body didn't match the expected shape. */
    class Decoding(val detail: String) : MyPBException("Risposta del server non valida.")

    /** Network failure (offline, timeout, TLS, ...). */
    class Transport(cause: Throwable) : MyPBException("Impossibile contattare il server. Controlla la connessione.", cause)
}

/** Status code and body of one HTTP response. */
class HttpResponse(val status: Int, val body: String)

/** Performs one HTTP request. Injected so tests can stub the network. */
fun interface Transport {
    suspend fun execute(request: Request): HttpResponse
}

/** Thin coroutine client for the MyPB API. */
class MyPBClient(
    val baseUrl: HttpUrl = PRODUCTION_BASE_URL,
    private val transport: Transport = okHttpTransport(defaultHttpClient),
) {
    /** `GET /aroundme` */
    suspend fun nearbyStations(search: NearbySearch): NearbySearchResult =
        get("aroundme", search.queryParameters) { NearbySearchResult.from(it.asObject()) }

    /** `GET /gestore/<id>` */
    suspend fun stationDetail(id: String): StationDetail =
        get("gestore/$id") { StationDetail.from(it.asObject()) }

    /** `GET /gestore/<id>/storico`: daily prices and statistics over [period]. */
    suspend fun priceHistory(id: String, period: HistoryPeriod): PriceHistory =
        get("gestore/$id/storico", period.queryParameters) { PriceHistory.from(it.asObject()) }

    /** `GET /status` */
    suspend fun priceStatus(): PriceStatus =
        get("status") { PriceStatus.from(it.asObject()) }

    // MARK: - Plumbing

    internal fun makeRequest(path: String, query: List<Pair<String, String>> = emptyList()): Request {
        val url = baseUrl.newBuilder().apply {
            path.split('/').forEach { addPathSegment(it) }
            query.forEach { (name, value) -> addQueryParameter(name, value) }
        }.build()
        return Request.Builder().url(url).header("Accept", "application/json").get().build()
    }

    private suspend fun <T> get(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        parse: (JsonElement) -> T,
    ): T {
        val response = try {
            transport.execute(makeRequest(path, query))
        } catch (e: IOException) {
            throw MyPBException.Transport(e)
        }

        if (response.status !in 200..299) {
            if (response.status == 404) throw MyPBException.NotFound()
            if (response.status in 400..499) {
                val message = runCatching {
                    ((json.parseToJsonElement(response.body) as JsonObject)["error"] as JsonPrimitive)
                        .takeIf { it.isString }?.content
                }.getOrNull()
                if (message != null) throw MyPBException.BadRequest(message)
            }
            throw MyPBException.Server(response.status)
        }

        return try {
            parse(json.parseToJsonElement(response.body))
        } catch (e: Exception) {
            throw MyPBException.Decoding(e.toString())
        }
    }

    companion object {
        val PRODUCTION_BASE_URL: HttpUrl = "https://mypb-api.fizban.net/v1".toHttpUrl()

        private val json = Json

        internal val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
        }

        fun okHttpTransport(client: OkHttpClient) = Transport { request ->
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { HttpResponse(it.code, it.body.string()) }
            }
        }
    }
}
