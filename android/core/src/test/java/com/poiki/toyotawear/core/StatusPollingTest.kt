package com.poiki.toyotawear.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.io.IOException
import java.util.concurrent.CancellationException
import kotlin.coroutines.*

class StatusPollingTest {
    private fun status(at: Long, lockAt: Long = at) = JSONObject().put("lastUpdateTimestamp", Instant.ofEpochMilli(at).toString())
        .put("doors", JSONObject().put("driver", JSONObject().put("lockStatus", JSONObject().put("status", "locked")
            .put("lastUpdateTimestamp", Instant.ofEpochMilli(lockAt).toString()))))

    private fun snapshot(st: JSONObject) = Snapshot.from(JSONObject().put("vehicle", JSONObject().put("vin", "TEST")).put("status", st))

    private fun <T> immediate(block: suspend () -> T): T {
        var result: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext
            override fun resumeWith(value: Result<T>) { result = value }
        })
        return checkNotNull(result).getOrThrow()
    }

    @Test
    fun keepsPollingUntilDoorComponentsConfirmWithoutReadingOtherEndpoints() {
        var calls = 0
        var clock = 0L
        val replies = listOf(status(3_000, 1_000), status(4_000))
        val result = immediate { Snapshot.awaitStatus(1_000,
            read = { assertTrue(it in 1..5_000); replies[calls++] }, pause = { clock += it },
            confirmed = { snapshot(it).confirmsLock("TEST", true, 2_000) }, clockMs = { clock }) }
        assertEquals(2, calls)
        assertTrue(snapshot(result!!).confirmsLock("TEST", true, 2_000))
    }

    @Test
    fun unchangedFutureTimestampNeverConfirmsTheCommand() {
        var clock = 0L
        val result = immediate { Snapshot.awaitStatus(100_000,
            read = { status(100_000) }, pause = { clock += it },
            confirmed = { throw AssertionError("An unchanged baseline must not reach confirmation") }, clockMs = { clock }) }
        assertEquals(100_000L, Snapshot.timestamp(result))
        assertTrue(clock < 30_000)
    }

    @Test
    fun timeSpentInReadsAndSchedulerIsPartOfTheDeadline() {
        var clock = 0L
        var calls = 0
        immediate { Snapshot.awaitStatus(1_000,
            read = { timeout -> assertTrue(timeout <= 5_000); calls++; clock += timeout; throw IOException("timeout") },
            pause = { clock += it }, timeoutMs = 8_000, clockMs = { clock }) }
        assertEquals(2, calls)
        assertEquals(8_000L, clock)
        calls = 0
        clock = 0
        immediate { Snapshot.awaitStatus(1_000, read = { calls++; status(1_000) },
            pause = { clock += 31_000 }, clockMs = { clock }) }
        assertEquals(0, calls)
    }

    @Test
    fun authenticationAndCancellationPropagateAndOldReadsAreNotPublished() {
        for (failure in listOf(ToyotaLoginError("expired"), ToyotaError(403, null, "denied"), CancellationException("changed"))) {
            assertThrows(failure.javaClass) { immediate { Snapshot.awaitStatus(1_000, read = { throw failure }, pause = {}) } }
        }
        var clock = 0L
        var calls = 0
        val seen = mutableListOf<Long?>()
        val replies = listOf(status(900), status(3_000, 1_000), status(2_000), status(4_000))
        immediate { Snapshot.awaitStatus(1_000, read = { replies[calls++] }, pause = { clock += it },
            onStatus = { seen += Snapshot.timestamp(it) }, confirmed = { snapshot(it).confirmsLock("TEST", true, 2_000) }, clockMs = { clock }) }
        assertEquals(listOf(3_000L, 4_000L), seen)
    }
}
