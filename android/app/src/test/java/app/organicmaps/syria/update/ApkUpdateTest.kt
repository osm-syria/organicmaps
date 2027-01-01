package app.organicmaps.syria.update

import android.app.Application
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The APK from our website: download with progress, going on from a partial file, checks, failures. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ApkUpdateTest {
    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val code = 27010201L
    private val requests = AtomicInteger()

    /** What the server does with the next requests: "ok", "chunked" (no size), "short" (stops early), "missing". */
    @Volatile
    private var mode = "ok"

    @Volatile
    private var lastRange: String? = null

    private lateinit var server: HttpServer
    private lateinit var dir: File
    private lateinit var url: String

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("apk-update").toFile()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/apps/app.apk") { exchange ->
            requests.incrementAndGet()
            val range = exchange.requestHeaders.getFirst("Range")
            lastRange = range
            val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
            when (mode) {
                "missing" -> exchange.sendResponseHeaders(404, -1)

                "chunked" -> {
                    exchange.sendResponseHeaders(200, 0)
                    exchange.responseBody.write(apk)
                }

                "short" -> {
                    exchange.sendResponseHeaders(200, apk.size.toLong())
                    exchange.responseBody.write(apk, 0, apk.size / 3)
                }

                else -> {
                    exchange.sendResponseHeaders(if (from > 0) 206 else 200, (apk.size - from).toLong())
                    exchange.responseBody.write(apk, from, apk.size - from)
                }
            }
            exchange.close()
        }
        server.start()
        url = "http://127.0.0.1:${server.address.port}/apps/app.apk"
    }

    @After
    fun tearDown() {
        server.stop(0)
        dir.deleteRecursively()
    }

    private fun update(size: Long = 0, sha256: String = "") =
        UpdateStatus.Update(code, "2027.01.02-1", false, url, size, sha256)

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private val downloaded get() = File(dir, "update-$code.apk")

    private val part get() = File(dir, "update-$code.apk.part")

    @Test
    fun downloadsWithProgressThenReady() {
        val progress = mutableListOf<Pair<Long, Long>>()
        val state = ApkUpdate.download(dir, url, update(apk.size.toLong(), sha256(apk))) { done, total ->
            progress += done to total
        }
        assertEquals(UpdateStatus.Install.Ready, state)
        assertArrayEquals(apk, downloaded.readBytes())
        assertFalse(part.exists())
        assertEquals(0L to apk.size.toLong(), progress.first())
        assertEquals(apk.size.toLong() to apk.size.toLong(), progress.last())
        assertTrue("Several steps", progress.size > 2)
    }

    @Test
    fun withoutSizeProgressHasNoTotal() {
        mode = "chunked"
        val totals = mutableSetOf<Long>()
        val state = ApkUpdate.download(dir, url, update()) { _, total -> totals += total }
        assertEquals(UpdateStatus.Install.Ready, state)
        assertEquals(setOf(0L), totals)
        assertNull(UpdateStatus.Install.Downloading(1000, 0).percent)
    }

    @Test
    fun serverErrorFails() {
        mode = "missing"
        assertEquals(UpdateStatus.Install.Failed(), ApkUpdate.download(dir, url, update()) { _, _ -> })
        assertFalse(downloaded.exists())
    }

    @Test
    fun brokenConnectionFailsThenGoesOnFromThePartialFile() {
        mode = "short"
        assertEquals(UpdateStatus.Install.Failed(), ApkUpdate.download(dir, url, update()) { _, _ -> })
        assertEquals("Kept for the next try", apk.size / 3L, part.length())

        mode = "ok"
        var first: Long = -1
        val state = ApkUpdate.download(dir, url, update(apk.size.toLong())) { done, _ -> if (first < 0) first = done }
        assertEquals(UpdateStatus.Install.Ready, state)
        assertEquals("bytes=${apk.size / 3}-", lastRange)
        assertEquals(apk.size / 3L, first)
        assertArrayEquals(apk, downloaded.readBytes())
    }

    @Test
    fun wrongSizeOrHashIsDeleted() {
        assertEquals(
            UpdateStatus.Install.Failed(),
            ApkUpdate.download(dir, url, update(size = apk.size + 1L)) { _, _ -> },
        )
        assertFalse(downloaded.exists())
        assertFalse("Not resumed from a bad file", part.exists())
        assertEquals(
            UpdateStatus.Install.Failed(),
            ApkUpdate.download(dir, url, update(sha256 = sha256(byteArrayOf(1)))) { _, _ -> },
        )
        assertFalse(downloaded.exists())
    }

    @Test
    fun aDownloadedApkIsNotDownloadedTwice() {
        ApkUpdate.download(dir, url, update()) { _, _ -> }
        assertEquals(1, requests.get())
        // The user left the installer: "Install" again uses the same file.
        assertEquals(UpdateStatus.Install.Ready, ApkUpdate.download(dir, url, update()) { _, _ -> })
        assertEquals(1, requests.get())
    }

    @Test
    fun anOlderDownloadIsDeleted() {
        val old = File(dir, "update-27010101.apk").apply { writeBytes(byteArrayOf(1, 2)) }
        val oldPart = File(dir, "update-27010102.apk.part").apply { writeBytes(byteArrayOf(1)) }
        ApkUpdate.download(dir, url, update()) { _, _ -> }
        assertFalse(old.exists())
        assertFalse(oldPart.exists())
        assertTrue(downloaded.exists())
    }

    @Test(expected = IOException::class)
    fun copyFailsWhenShorterThanAnnounced() {
        ApkUpdate.copy(ByteArrayInputStream(ByteArray(10)), ByteArrayOutputStream(), 0, 20) { _, _ -> }
    }

    @Test
    fun problemChecksSizeAndHash() {
        val file = File(dir, "x.apk").apply { writeBytes(apk) }
        assertNull(ApkUpdate.problem(file, 0, ""))
        assertNull(ApkUpdate.problem(file, apk.size.toLong(), sha256(apk)))
        assertTrue(ApkUpdate.problem(file, 5, "")!!.startsWith("size"))
        assertEquals("SHA-256 differs", ApkUpdate.problem(file, 0, sha256(byteArrayOf(0))))
    }
}
