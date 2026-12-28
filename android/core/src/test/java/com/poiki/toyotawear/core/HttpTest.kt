package com.poiki.toyotawear.core

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.io.IOException

class HttpTest {
    @Test
    fun slowlyArrivingHeadersCannotOutliveTheTotalTimeout() {
        val server = ServerSocket(0)
        val executor = Executors.newSingleThreadExecutor()
        executor.submit {
            server.accept().use { socket ->
                val input = socket.getInputStream().bufferedReader()
                while (!input.readLine().isNullOrEmpty()) { }
                try {
                    val out = socket.getOutputStream()
                    for (byte in "HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".toByteArray()) {
                        out.write(byte.toInt())
                        out.flush()
                        Thread.sleep(30)
                    }
                } catch (_: IOException) {
                    // The deadline disconnects the deliberately slow test server.
                }
            }
        }
        try {
            val started = System.nanoTime()
            assertThrows(SocketTimeoutException::class.java) {
                Http.request("GET", "http://127.0.0.1:${server.localPort}/", emptyMap(), timeoutMs = 150)
            }
            assertTrue("Headers must obey the same total timeout", (System.nanoTime() - started) / 1_000_000 < 800)
        } finally { server.close(); executor.shutdownNow() }
    }

    @Test
    fun smallResponseChunksCannotKeepARequestAliveIndefinitely() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            try {
                exchange.sendResponseHeaders(200, 20)
                exchange.responseBody.use { out -> repeat(20) {
                    out.write('a'.code)
                    out.flush()
                    Thread.sleep(60)
                } }
            } catch (_: IOException) {
                // The client intentionally times out and closes the test connection.
            } finally { exchange.close() }
        }
        server.start()
        try {
            val started = System.nanoTime()
            assertThrows(SocketTimeoutException::class.java) {
                Http.request("GET", "http://127.0.0.1:${server.address.port}/", emptyMap(), timeoutMs = 250)
            }
            assertTrue("The full slow response takes 1200 ms", (System.nanoTime() - started) / 1_000_000 < 900)
        } finally { server.stop(0) }
    }

    @Test
    fun postBodiesErrorBodiesAndRedirectsKeepTheirContracts() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var posted: String? = null
        var reachedRedirect = false
        server.createContext("/post") { exchange ->
            posted = exchange.requestBody.bufferedReader().use { it.readText() }
            val bytes = "{\"message\":\"á\"}".toByteArray()
            exchange.sendResponseHeaders(403, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/redirect") { exchange ->
            exchange.responseHeaders.add("Location", "/target")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/target") { exchange -> reachedRedirect = true; exchange.sendResponseHeaders(200, -1); exchange.close() }
        server.start()
        try {
            val root = "http://127.0.0.1:${server.address.port}"
            val result = Http.request("POST", "$root/post", emptyMap(), "request".toByteArray(), timeoutMs = 2_000)
            assertEquals("request", posted)
            assertEquals(403, result.code)
            assertEquals("{\"message\":\"á\"}", result.body)
            val redirect = Http.request("GET", "$root/redirect", emptyMap(), followRedirects = false, timeoutMs = 2_000)
            assertEquals(302, redirect.code)
            assertEquals("/target", redirect.location)
            assertFalse(reachedRedirect)
        } finally { server.stop(0) }
    }
}
