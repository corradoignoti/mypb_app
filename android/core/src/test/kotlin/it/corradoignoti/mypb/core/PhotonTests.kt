package it.corradoignoti.mypb.core

import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Fixtures in resources/photon/ are real responses of photon.komoot.io.
private fun photonFixture(name: String): String =
    requireNotNull(object {}.javaClass.getResource("/photon/$name.json")) { "fixture $name" }.readText()

class PhotonTests {
    @Test fun addresses() {
        val places = PhotonClient.parse(photonFixture("photon_via_roma"))
        assertEquals(6, places.size)
        val first = places.first()
        assertEquals("Via Roma 1", first.title)
        assertEquals("Santa Cristina Gela, Palermo", first.subtitle)
        assertEquals(37.9847842, first.latitude)
        assertEquals(13.328436, first.longitude)
        assertEquals("Via Roma 1, Santa Cristina Gela", first.originTitle)
    }

    @Test fun namedPlacesWithoutDuplicates() {
        val places = PhotonClient.parse(photonFixture("photon_colosseo"))
        val first = places.first()
        assertEquals("Colosseo", first.title)
        // county "Roma Capitale" repeats the city: left out
        assertEquals("Piazza del Colosseo, Roma", first.subtitle)
        assertEquals("Colosseo, Piazza del Colosseo", first.originTitle)
        assertEquals(places.size, places.map { it.title to it.subtitle }.distinct().size)
        assertTrue(places.size < 6)
    }

    @Test fun noResults() {
        assertEquals(emptyList(), PhotonClient.parse(photonFixture("photon_empty")))
    }

    @Test fun skipsFeaturesWithoutCoordinatesOrNames() {
        val places = PhotonClient.parse(
            """{"features":[
              {"geometry":{"coordinates":[12.5]},"properties":{"name":"A"}},
              {"geometry":{"coordinates":[12.5,41.9]},"properties":{}},
              {"geometry":{"coordinates":[12.5,41.9]},"properties":{"city":"Roma"}}]}""",
        )
        assertEquals(listOf(PlaceSuggestion("Roma", "", 41.9, 12.5)), places)
        assertEquals("Roma", places.first().originTitle)
    }

    @Test fun buildsRequest() = runBlocking {
        var request: Request? = null
        val client = PhotonClient("https://example.test".toHttpUrl()) {
            request = it
            HttpResponse(200, photonFixture("photon_empty"))
        }
        assertEquals(emptyList(), client.search("ab")) // too short: no request
        assertNull(request)

        client.search(" via roma ", near = Coordinate(41.902_8, 12.496_4))
        val url = assertNotNull(request).url
        assertEquals("/api", url.encodedPath)
        assertEquals("via roma", url.queryParameter("q"))
        assertEquals(PhotonClient.ITALY_BBOX, url.queryParameter("bbox"))
        // rounded to ~10 km
        assertEquals("41.9", url.queryParameter("lat"))
        assertEquals("12.5", url.queryParameter("lon"))
        assertNull(url.queryParameter("lang"))
        assertTrue(request!!.header("User-Agent")!!.startsWith("MyPB-Android"))
    }

    @Test fun mapsFailures() = runBlocking<Unit> {
        val offline = PhotonClient("https://example.test".toHttpUrl()) { throw IOException("offline") }
        assertFailsWith<MyPBException.Transport> { offline.search("via roma") }
        val busy = PhotonClient("https://example.test".toHttpUrl()) { HttpResponse(429, "") }
        assertFailsWith<MyPBException.Server> { busy.search("via roma") }
        val garbage = PhotonClient("https://example.test".toHttpUrl()) { HttpResponse(200, "[]") }
        assertFailsWith<MyPBException.Decoding> { garbage.search("via roma") }
    }
}
