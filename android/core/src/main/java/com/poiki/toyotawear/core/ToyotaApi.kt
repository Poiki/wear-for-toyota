package com.poiki.toyotawear.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import java.net.SocketTimeoutException
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * MyToyota EU backend: reads, the "wake" request and the remote commands. Blocking; one request at a
 * time (Toyota's gateway rate-limits bursts). [tokens] must return fresh tokens, refreshing if needed.
 */
class ToyotaApi internal constructor(
    private val tokens: () -> Tokens,
    private val renew: ((Tokens) -> Tokens)?,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000 },
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    private val request: (String, String, Map<String, String>, ByteArray?, Boolean, Int) -> HttpResult,
) {
    constructor(tokens: () -> Tokens, renew: ((Tokens) -> Tokens)? = null) : this(tokens, renew, request = { method, url, headers, body, redirects, timeout ->
        Http.request(method, url, headers, body, redirects, timeout)
    })

    @Volatile private var active = true
    private val transportLock = ReentrantLock()

    fun invalidate() { active = false }

    fun checkActive() { if (!active) throw CancellationException("Toyota session changed") }

    fun vehicles(): JSONArray = call("GET", ToyotaConst.VEHICLES, null).getJSONArray("payload")
    fun status(vin: String, timeoutMs: Int = 20_000, retry: Boolean = true): JSONObject = payload("GET", ToyotaConst.STATUS, vin, timeoutMs, retry)
    fun telemetry(vin: String, timeoutMs: Int = 20_000, retry: Boolean = true): JSONObject = payload("GET", ToyotaConst.TELEMETRY, vin, timeoutMs, retry)
    fun electric(vin: String, timeoutMs: Int = 20_000, retry: Boolean = true): JSONObject = payload("GET", ToyotaConst.ELECTRIC, vin, timeoutMs, retry)
    fun location(vin: String, timeoutMs: Int = 20_000, retry: Boolean = true): JSONObject = payload("GET", ToyotaConst.LOCATION, vin, timeoutMs, retry)
    fun climateStatus(vin: String, timeoutMs: Int = 20_000, retry: Boolean = true): JSONObject =
        call("GET", ToyotaConst.CLIMATE_STATUS, vin, retry = retry, timeoutMs = timeoutMs).getJSONObject("payload")

    fun refreshClimateStatus(vin: String, timeoutMs: Int = 5_000) { call("POST", "/v1/remote/refresh-climate-status", vin, timeoutMs = timeoutMs) }
    /** One recent page, without GPS routes or a wake/remote command. */
    fun trips(vin: String): TripHistory {
        // shortcut: first 50 trips only; follow nextOffset when full-period comparisons are added.
        val today = java.time.LocalDate.now()
        return TripHistory.from(payload("GET", "/v1/trips?from=${today.minusDays(29)}&to=$today&route=false&summary=true&limit=50&offset=0", vin))
    }

    /** Saved climate settings (temperature, duration, options); Toyota answers an empty body when remote services are inactive. */
    fun climateSettings(vin: String): JSONObject? = call("GET", ToyotaConst.CLIMATE_SETTINGS, vin).optJSONObject("payload")

    /** Asks the car to upload fresh status. True when Toyota accepted the request (returnCode 000000). */
    fun wake(vin: String, timeoutMs: Int = 5_000): Boolean =
        call("POST", ToyotaConst.WAKE_STATUS, vin, timeoutMs = timeoutMs).optJSONObject("payload")?.optString("returnCode") == "000000"

    /** door-lock / door-unlock. Toyota only acknowledges; execution must be verified by reading the status afterwards. */
    fun command(vin: String, name: String, timeoutMs: Int = 10_000) {
        call("POST", ToyotaConst.COMMAND, vin, JSONObject().put("command", name).toString(), timeoutMs = timeoutMs)
    }

    /** Starts or stops the climate in one request. True when Toyota accepted it (some cars omit returnCode). */
    fun climate(vin: String, start: Boolean, tempC: Double, durationMin: Int, saved: JSONObject?, timeoutMs: Int = 10_000): Boolean {
        val body = Climate.request(start, tempC, durationMin, saved)
        val code = call("POST", ToyotaConst.CLIMATE_CONTROL, vin, body.toString(), timeoutMs = timeoutMs).optJSONObject("payload")?.optString("returnCode")
        return code.isNullOrEmpty() || code == "000000"
    }

    private fun payload(method: String, path: String, vin: String, timeoutMs: Int = 20_000, retry: Boolean = true): JSONObject =
        call(method, path, vin, timeoutMs = timeoutMs, retry = retry).getJSONObject("payload")

    private fun call(method: String, path: String, vin: String?, body: String? = null, retry: Boolean = true, timeoutMs: Int = 20_000): JSONObject {
        require(timeoutMs > 0)
        val deadline = clockMs() + timeoutMs
        if (!transportLock.tryLock(remaining(deadline).toLong(), TimeUnit.MILLISECONDS)) throw SocketTimeoutException("Toyota request queue timed out")
        try {
            var backoffMs = 2_000L
            var renewed = false
            val bytes = body?.toByteArray() ?: if (method == "POST") ByteArray(0) else null
            while (true) {
                checkActive()
                val t = tokens()
                checkActive()
                val r = request(method, ToyotaConst.API_BASE + path, headers(vin, t), bytes, false, remaining(deadline))
                checkActive()
                remaining(deadline)
                if (r.code in 200..299) return if (r.body.isBlank()) JSONObject() else JSONObject(r.body)
                if (r.code == 401 && renew != null) {
                    if (renewed) throw ToyotaLoginError("Toyota rejected the renewed session")
                    val next = renew.invoke(t)
                    checkActive()
                    if (next.uuid != t.uuid || next.brand != t.brand) throw ToyotaLoginError("Toyota session identity changed")
                    renewed = true
                    if (method == "GET") continue
                }
                // A command may have reached the car even when the gateway reports an error.
                if (retry && method == "GET" && (r.code == 429 || r.code >= 500) && backoffMs <= 8_000) {
                    if (remaining(deadline) <= backoffMs) throw ToyotaError(r.code, apiCode(r.body), "Toyota retry budget exhausted")
                    pause(backoffMs)
                    backoffMs *= 2
                    continue
                }
                throw ToyotaError(r.code, apiCode(r.body), "Toyota ${r.code} ${apiCode(r.body) ?: ""}".trim())
            }
        } finally {
            transportLock.unlock()
        }
    }

    private fun remaining(deadline: Long): Int = (deadline - clockMs()).takeIf { it > 0 }?.toInt()
        ?: throw SocketTimeoutException("Toyota request timed out")

    private fun apiCode(body: String): String? = runCatching {
        JSONObject(body).getJSONObject("status").getJSONArray("messages").getJSONObject(0).getString("responseCode")
    }.getOrNull()

    private fun headers(vin: String?, t: Tokens): Map<String, String> {
        val h = mutableMapOf(
            "x-api-key" to ToyotaConst.API_KEY,
            "API_KEY" to ToyotaConst.API_KEY,
            "x-guid" to t.uuid,
            "guid" to t.uuid,
            "x-client-ref" to hmacSha256(ToyotaConst.CLIENT_VERSION, t.uuid),
            "x-correlationid" to UUID.randomUUID().toString(),
            "x-appversion" to ToyotaConst.CLIENT_VERSION,
            "x-osname" to ToyotaConst.OS_NAME,
            "x-channel" to "ONEAPP",
            "x-brand" to t.brand,
            "x-region" to ToyotaConst.REGION,
            "x-user-region" to ToyotaConst.REGION,
            "authorization" to "Bearer ${t.accessToken}",
            "user-agent" to ToyotaConst.USER_AGENT,
            "accept" to "application/json",
            "content-type" to "application/json",
        )
        if (t.brand == "L") {
            h["x-appbrand"] = "L"
            h["brand"] = "L"
        }
        if (vin != null) h["vin"] = vin
        return h
    }

    private fun hmacSha256(key: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
        return mac.doFinal(message.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
