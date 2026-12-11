package com.zivett.app

import com.zivett.app.core.models.Job
import com.zivett.app.core.models.JobResponse
import com.zivett.app.core.models.JobStatus
import com.zivett.app.core.models.statusMoved
import com.zivett.app.core.network.ApiError
import com.zivett.app.core.network.JsonCoding
import com.zivett.app.core.network.PreviewApiClient
import com.zivett.app.features.company.CompanyJobDetailModel
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/// Advancing sends the stage the button showed; a 409 `status_moved`
/// carries the server's job, which the page swaps in.
class AdvanceFromTest {
    private fun movedBody(job: Job): ByteArray {
        val jobJson = JsonCoding.json.encodeToJsonElement(Job.serializer(), job)
        return JsonObject(mapOf(
            "message" to JsonPrimitive("Z-TEST05 has already moved on. Refresh to see where it is."),
            "code" to JsonPrimitive("status_moved"),
            "job" to jobJson,
        )).toString().toByteArray()
    }

    @Test fun theConflictDecodesTheServersJob() {
        val error = ApiError.Conflict("moved", movedBody(Fixtures.job(id = 5, status = JobStatus.IN_PROGRESS)))
        assertEquals(JobStatus.IN_PROGRESS, error.statusMoved?.job?.status)

        // Any other conflict is not a status move.
        assertNull(ApiError.Conflict("busy", """{"code":"schedule_conflict"}""".toByteArray()).statusMoved)
        assertNull(ApiError.NotFound.statusMoved)
    }

    @Test fun aStatusMoveSwapsInTheServersJobAndSaysSo() = runTest {
        val client = PreviewApiClient(mapOf("api/company/jobs/5" to JobResponse(Fixtures.job(id = 5, status = JobStatus.ARRIVED))))
        val model = CompanyJobDetailModel(5, client)
        model.load()

        client.errors["api/company/jobs/5/advance"] = ApiError.Conflict("Z-TEST05 has already moved on. Refresh to see where it is.", movedBody(Fixtures.job(id = 5, status = JobStatus.IN_PROGRESS)))
        model.advance()

        assertEquals(JobStatus.IN_PROGRESS, model.job?.status)
        assertEquals("Z-TEST05 has already moved on. Refresh to see where it is.", model.toast)
        assertEquals("POST api/company/jobs/5/advance", client.sent.last())
    }

    @Test fun theBodyNamesTheStageBeingLeft() {
        val request = com.zivett.app.core.models.CompanyEndpoints.advance(5, JobStatus.ARRIVED.wire)
        assertEquals("api/company/jobs/5/advance", request.path)
        assertEquals("""{"from":"arrived"}""", JsonCoding.json.encodeToString(com.zivett.app.core.models.AdvanceBody.serializer(), com.zivett.app.core.models.AdvanceBody(JobStatus.ARRIVED.wire)))
    }
}
