package com.zivett.app.features.shared

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zivett.app.core.models.JobLocation
import com.zivett.app.core.realtime.RealtimeEvents
import kotlinx.coroutines.CancellationException

/// The pro's breadcrumb trail behind `JobTrackingMap`. `load` is the
/// initial read and the poll fallback (the whole trail); a live
/// `location.updated` ping (`{ id, at }`, no position) fetches only the
/// points after the last one drawn and appends them. One fetch at a time:
/// pings that land meanwhile fold into one more fetch.
class LiveTrail(private val fetch: suspend (after: Int?) -> JobLocation) {
    var location by mutableStateOf<JobLocation?>(null)
        private set

    private var fetching = false
    private var again = false

    /// The newest drawn point's id; null before any (or on an older server).
    val lastId: Int? get() = location?.points?.mapNotNull { it.id }?.maxOrNull()

    suspend fun load() {
        location = try { fetch(null) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }

    suspend fun ping(event: String, payload: String) {
        if (event != RealtimeEvents.locationUpdated) return
        val ping = RealtimeEvents.locationPing(payload) ?: return
        val last = lastId
        if (last != null && ping.id <= last) return
        if (fetching) { again = true; return }

        fetching = true
        try {
            do {
                again = false
                val after = lastId
                val newer = try { fetch(after) } catch (e: CancellationException) { throw e } catch (_: Exception) { break }
                location = merge(location, newer, after)
            } while (again)
        } finally {
            fetching = false
        }
    }

    private fun merge(current: JobLocation?, newer: JobLocation, after: Int?): JobLocation {
        // Nothing to append to: what came back is the whole trail.
        if (current == null || after == null) return newer
        val known = current.points.mapNotNull { it.id }.toSet()
        val fresh = newer.points.filter { it.id == null || it.id !in known }
        if (fresh.isEmpty()) return current
        return current.copy(points = current.points + fresh, updatedAt = newer.updatedAt ?: fresh.last().at ?: current.updatedAt)
    }
}
