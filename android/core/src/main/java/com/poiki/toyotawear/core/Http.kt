package com.poiki.toyotawear.core

import java.net.HttpURLConnection
import java.net.URL
import java.net.SocketTimeoutException
import java.io.IOException
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal class HttpResult(val code: Int, val body: String, val location: String?)

/** Thin blocking wrapper over the platform HttpURLConnection: TLS, gzip and HTTP/1.1 are all we need. */
internal object Http {
    private val timeouts = ScheduledThreadPoolExecutor(1) { task ->
        Thread(task, "Toyota HTTP deadline").apply { isDaemon = true }
    }.apply { removeOnCancelPolicy = true }

    fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray? = null,
        followRedirects: Boolean = true,
        timeoutMs: Int = 20_000,
    ): HttpResult {
        require(timeoutMs > 0)
        val deadline = System.nanoTime() / 1_000_000 + timeoutMs
        fun remaining(): Int = (deadline - System.nanoTime() / 1_000_000).takeIf { it > 0 }?.toInt()
            ?: throw SocketTimeoutException("HTTP request timed out")
        val c = URL(url).openConnection() as HttpURLConnection
        val cutoff = timeouts.schedule({ c.disconnect() }, remaining().toLong(), TimeUnit.MILLISECONDS)
        try {
            c.requestMethod = method
            c.instanceFollowRedirects = followRedirects
            c.connectTimeout = remaining()
            c.readTimeout = remaining()
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
            }
            c.connect()
            c.readTimeout = remaining()
            if (body != null) {
                c.outputStream.use { it.write(body) }
            }
            c.readTimeout = remaining()
            val code = c.responseCode
            c.readTimeout = remaining()
            val stream = if (code >= 400) c.errorStream else c.inputStream
            val text = stream?.bufferedReader()?.use { reader ->
                val out = StringBuilder()
                val buffer = CharArray(4096)
                while (true) {
                    c.readTimeout = remaining()
                    val count = reader.read(buffer)
                    if (count < 0) break
                    out.append(buffer, 0, count)
                }
                out.toString()
            } ?: ""
            remaining()
            return HttpResult(code, text, c.getHeaderField("Location"))
        } catch (e: IOException) {
            if (System.nanoTime() / 1_000_000 >= deadline && e !is SocketTimeoutException) {
                throw SocketTimeoutException("HTTP request timed out").apply { initCause(e) }
            }
            throw e
        } finally {
            cutoff.cancel(false)
            c.disconnect()
        }
    }
}
