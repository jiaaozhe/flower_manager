package com.flowermanager.data

import com.flowermanager.data.backup.WebDavClient
import com.flowermanager.data.backup.WebDavException
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
class WebDavClientTest {

    private lateinit var server: MockWebServer
    private val storedFiles = mutableMapOf<String, ByteArray>()

    @Before
    fun setUp() {
        storedFiles.clear()
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val auth = request.getHeader("Authorization")
                if (auth != "Basic dXNlcjpwYXNz") {
                    return MockResponse().setResponseCode(401)
                }
                val path = request.path ?: "/"
                return when (request.method) {
                    "MKCOL" -> MockResponse().setResponseCode(201)
                    "PUT" -> {
                        storedFiles[path] = request.body.readByteArray()
                        MockResponse().setResponseCode(201)
                    }
                    "GET" -> {
                        val data = storedFiles[path]
                            ?: return MockResponse().setResponseCode(404)
                        MockResponse().setResponseCode(200).setBody(okio.Buffer().write(data))
                    }
                    "DELETE" -> {
                        storedFiles.remove(path)
                        MockResponse().setResponseCode(204)
                    }
                    "PROPFIND" -> {
                        val itemsXml = storedFiles.entries.joinToString("\n") { (p, bytes) ->
                            """
                            <d:response>
                              <d:href>$p</d:href>
                              <d:propstat>
                                <d:prop>
                                  <d:resourcetype/>
                                  <d:getcontentlength>${bytes.size}</d:getcontentlength>
                                  <d:getlastmodified>Mon, 28 Dec 2026 13:49:55 GMT</d:getlastmodified>
                                </d:prop>
                              </d:propstat>
                            </d:response>
                            """.trimIndent()
                        }
                        val xml = buildString {
                            append("""<?xml version="1.0" encoding="utf-8"?>""")
                            append("""<d:multistatus xmlns:d="DAV:">""")
                            append("""<d:response><d:href>/dav/flower-manager-backups/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>""")
                            append(itemsXml)
                            append("""</d:multistatus>""")
                        }
                        MockResponse().setResponseCode(207).setBody(xml)
                    }
                    else -> MockResponse().setResponseCode(405)
                }
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun webDavRoundTripUploadListDownloadDelete() {
        val client = WebDavClient(
            rawUrl = server.url("/dav/").toString(),
            remoteDir = "flower-manager-backups",
            username = "user",
            password = "pass",
        )
        client.testConnection()

        val tempDir = Files.createTempDirectory("webdav-test-").toFile()
        try {
            val payload = File(tempDir, "upload.zip").apply { writeText("zip-payload-v1") }
            val filename = "flower-manager-20261228-214955.zip"
            client.uploadFile(filename, payload)

            val list = client.listBackups()
            assertEquals(1, list.size)
            assertEquals(filename, list.first().name)
            assertEquals(payload.length(), list.first().size)
            assertEquals("2026-12-28T13:49:55Z", list.first().modifiedAt)

            val downloaded = File(tempDir, "downloaded.zip")
            client.downloadFile(filename, downloaded)
            assertEquals("zip-payload-v1", downloaded.readText())

            client.deleteFile(filename)
            assertEquals(0, client.listBackups().size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun webDavAuthFailureReturnsFriendlyChineseMessage() {
        val client = WebDavClient(
            rawUrl = server.url("/dav/").toString(),
            remoteDir = "flower-manager-backups",
            username = "wrong",
            password = "bad",
        )
        var message = ""
        try {
            client.testConnection()
        } catch (e: WebDavException) {
            message = e.message.orEmpty()
        }
        assertTrue(message.contains("认证失败"))
    }
}
