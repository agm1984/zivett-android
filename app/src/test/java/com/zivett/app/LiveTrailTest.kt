package com.zivett.app

import com.zivett.app.core.models.CustomerEndpoints
import com.zivett.app.core.models.JobArea
import com.zivett.app.core.models.JobLocation
import com.zivett.app.core.realtime.RealtimeEvents
import com.zivett.app.features.shared.LiveTrail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/// `location.updated` is a ping (`{ id, at }`): the trail fetches
/// `?after={last drawn id}` and appends, one request at a time.
class LiveTrailTest {
    private fun point(id: Int) = JobLocation.Point(lat = 49.0 + id / 1000.0, lng = -123.0, id = id)
    private fun ping(id: Int) = """{"id":$id,"at":"2026-11-28T20:00:00.000000Z"}"""

    @Test fun theRequestAsksForPointsAfterTheLastOne() {
        assertEquals(listOf("after" to "12"), CustomerEndpoints.location(5, 12).query)
        assertEquals(emptyList<Pair<String, String>>(), CustomerEndpoints.location(5).query)
        assertEquals("api/company/jobs/5/location", JobArea.companyThread.location(5, null).path)
    }

    @Test fun aNewerPingAppendsWhatComesAfterTheLastPoint() = runTest {
        val asked = mutableListOf<Int?>()
        val trail = LiveTrail { after ->
            asked += after
            if (after == null) JobLocation(listOf(point(1), point(2))) else JobLocation(listOf(point(3)))
        }
        trail.load()

        trail.ping(RealtimeEvents.locationUpdated, ping(2)) // already drawn
        trail.ping("job.updated", ping(9)) // another event
        trail.ping(RealtimeEvents.locationUpdated, ping(3))

        assertEquals(listOf(null, 2), asked)
        assertEquals(listOf(1, 2, 3), trail.location?.points?.map { it.id })
    }

    @Test fun pingsDuringAFetchFoldIntoOneMore() = runTest {
        val asked = mutableListOf<Int?>()
        val gate = CompletableDeferred<Unit>()
        var next = 3
        val trail = LiveTrail { after ->
            asked += after
            when (after) {
                null -> JobLocation(listOf(point(1), point(2)))
                2 -> { gate.await(); JobLocation(listOf(point(next++))) }
                else -> JobLocation(listOf(point(next++), point(next++)))
            }
        }
        trail.load()

        launch { trail.ping(RealtimeEvents.locationUpdated, ping(3)) }
        advanceUntilIdle()
        // Two more pings while the first fetch is out: no request yet.
        trail.ping(RealtimeEvents.locationUpdated, ping(4))
        trail.ping(RealtimeEvents.locationUpdated, ping(5))
        assertEquals(listOf(null, 2), asked)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(null, 2, 3), asked)
        assertEquals(listOf(1, 2, 3, 4, 5), trail.location?.points?.map { it.id })
    }
}
