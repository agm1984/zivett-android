@file:UseSerializers(LaravelInstantSerializer::class)

package com.zivett.app.core.models

import com.zivett.app.core.network.ApiError
import com.zivett.app.core.network.ApiRequest
import com.zivett.app.core.network.ApiRequest.Method
import com.zivett.app.core.network.JsonCoding
import com.zivett.app.core.network.LaravelInstantSerializer
import com.zivett.app.core.network.PhpRatesSerializer
import com.zivett.app.core.media.PreparedMedia
import com.zivett.app.core.network.MultipartForm
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/// The company setup/approval pipeline (`OrganizationController::payload`
/// and the dashboard). Steps are heterogeneous so everything is optional.
@Serializable
data class CompanySetup(
    /// `draft` · `submitted` · `approved` (see the web's setup banner).
    val status: String,
    val submittedAt: Instant? = null,
    val steps: Steps,
    val actionNeeded: Boolean? = null,
) {
    @Serializable
    data class Document(
        val kind: String,
        val label: String,
        /// `missing` · `pending` · `approved` · `rejected`
        val status: String,
        val rejectionReason: String? = null,
        val documentId: Int? = null,
        val originalName: String? = null,
        /// `YYYY-MM-DD`, or null when no date was given.
        val expiresAt: String? = null,
    )

    @Serializable
    // The server's `plan` step is deliberately NOT modelled: the app
    // never sells or nudges a plan (store policy — see PARITY.md).
    data class Steps(val profile: Step, val details: Step, val credentials: Step, val plan: Plan? = null) {
        /// The membership pick — LAST in the flow since 2026-11-18, like the
        /// web wizard. Absent on servers older than the plan step.
        @Serializable data class Plan(val complete: Boolean = false, val planName: String? = null)

        @Serializable
        data class Step(
            val complete: Boolean = false,
            val missing: List<String>? = null,
            val uploaded: Int? = null,
            val total: Int? = null,
            val documents: List<Document>? = null,
            val optionalDocuments: List<Document>? = null,
            /// Credentials only: labels of uploaded REQUIRED documents that
            /// run out but carry no expiry date yet (["Insurance"]). While
            /// it's non-empty the step isn't complete and submitting 422s.
            /// Absent on an older server.
            val missingExpiry: List<String>? = null,
        )
    }
}

/// `GET /api/company/dashboard`.
@Serializable
data class CompanyDashboard(val approved: Boolean = false, val stripePayouts: StripePayouts, val setup: CompanySetup, val stats: Stats) {
    @Serializable data class StripePayouts(val required: Boolean = false, val ready: Boolean = true)
    @Serializable data class Stats(val opportunities: Int = 0, val activeJobs: Int = 0, val rating: Double? = null, val payoutPending: Int = 0)
}

/// `GET /api/company/opportunities` — the open marketplace feed.
@Serializable
data class OpportunitiesResponse(
    val opportunities: List<Job> = emptyList(),
    val cooldownUntil: Instant? = null,
    val leads: Leads = Leads(),
    val commissionBps: Int = 1500,
    /// Published labour rate per category id (JSON object keys).
    @Serializable(with = PhpRatesSerializer::class) val hourlyRates: Map<String, Int> = emptyMap(),
    /// False only on the stripe driver before Connect onboarding — the
    /// composer warns up front instead of letting the submit 422.
    val payoutsReady: Boolean? = null,
    /// "Quoted by your team" (2026-10-29): the org's pending quotes (with
    /// `job` + `submitted_by`) on jobs still in the quote window. Quoting
    /// takes a job off `opportunities` for the whole org, so these say
    /// where it went. Absent on older servers.
    val quoted: List<Quote> = emptyList(),
) {
    @Serializable data class Leads(val limit: Int? = null, val remaining: Int? = null)
}

@Serializable
data class RateBody(val hourlyRateCents: Int)

/// `PATCH /api/company/rates/{category}` — category id → cents.
@Serializable
data class RatesResponse(@Serializable(with = PhpRatesSerializer::class) val hourlyRates: Map<String, Int> = emptyMap())

/// `GET /api/company/quotes`.
@Serializable
data class CompanyQuotesResponse(val quotes: List<Quote> = emptyList(), @Serializable(with = PhpRatesSerializer::class) val hourlyRates: Map<String, Int> = emptyMap(), val commissionBps: Int = 1500)

/// The job summary riding a company-side quote (`QuoteResource` with
/// `job` loaded).
@Serializable
data class QuoteJob(
    val id: Int,
    val code: String? = null,
    val title: String,
    val issue: String? = null,
    val intakeAnswers: List<IntakeAnswer>? = null,
    val mode: String? = null,
    val estimateMin: Int? = null,
    val estimateMax: Int? = null,
    val availabilityWindows: List<AvailabilityWindow>? = null,
    /// Annotated on pending quotes so the revise picker stays live.
    val companyWindows: List<CompanyWindow>? = null,
    val category: JobCategory? = null,
    /// The booker's photos (My quotes thumbnails + the revise composer).
    val photos: List<JobPhoto>? = null,
    /// A JobStatus value — kept a string so an unknown status never fails
    /// the list. "cancelled" turns a declined quote into "Job cancelled".
    val status: String? = null,
    /// False = still in ZiVETT's review queue; true = the booker has it.
    /// Absent on older servers → false.
    val quotesReleased: Boolean = false,
)

/// `GET /api/company/payouts`.
@Serializable
data class PayoutsResponse(val summary: Summary, val payouts: List<Payout> = emptyList()) {
    @Serializable data class Summary(val pendingCents: Int = 0, val paidCents: Int = 0, val paidThisMonthCents: Int = 0)
    @Serializable
    data class Payout(
        val id: Int,
        val amountCents: Int,
        val status: String,
        val scheduledAt: Instant? = null,
        val paidAt: Instant? = null,
        val invoiceNumber: String? = null,
        val jobCode: String? = null,
        val jobTitle: String? = null,
        /// The monthly payout account fee this payout carried, already
        /// taken out of `amountCents`.
        val connectFeeCents: Int = 0,
    )
}

/// `GET /api/company/availability` + calendar.
@Serializable
data class AvailabilityResponse(
    val workingDays: List<Int>? = null,
    val blockedDates: List<BlockedDate> = emptyList(),
    val blockedWindows: List<WeeklyBlock>? = null,
    val windowCapacity: Int? = null,
) {
    /// `window` null = the whole day is blocked.
    @Serializable data class BlockedDate(val id: Int, val date: String, val window: String? = null)
}

/// `GET /api/company/passport`.
@Serializable
data class PassportResponse(val passport: Passport, val editable: CompanyDetails? = null) {
    @Serializable
    data class Passport(
        val name: String,
        val number: String? = null,
        val approved: Boolean = false,
        val documents: Documents,
        val credentials: List<Credential> = emptyList(),
        /// The company's logo; null until one is uploaded (and from servers that
        /// predate it), when the header shows initials instead.
        val logoUrl: String? = null,
    ) {
        @Serializable data class Documents(val uploaded: Int = 0, val total: Int = 4)
        @Serializable
        data class Credential(
            val field: String,
            /// Absent on informational rows (address, service area…).
            val key: String? = null,
            val value: String? = null,
            val status: String? = null,
            val verifiedAt: String? = null,
            val expiresAt: String? = null,
            val rejectionReason: String? = null,
            /// Document rows only (photo_id, license, insurance…).
            val kind: String? = null,
            val documentId: Int? = null,
            /// The uploaded file's mime, for the in-app viewer.
            val documentMime: String? = null,
            /// Document rows: whether approval needs it (absent on an older server).
            val required: Boolean? = null,
        ) {
            val rowId: String get() = key ?: kind ?: this.field
        }
    }
}

/// Trade categories, rates, radius, modes — the "details" the passport
/// and organization pages edit.
@Serializable
data class CompanyDetails(
    val canManage: Boolean? = null,
    val categoryOptions: List<CategoryOption> = emptyList(),
    val selectedCategoryIds: List<Int> = emptyList(),
    @Serializable(with = PhpRatesSerializer::class) val categoryRates: Map<String, Int>? = null,
    val serviceRadiusKm: Int? = null,
    val availabilityModes: List<String>? = null,
    /// ISO weekdays 1–7; null = every day.
    val workingDays: List<Int>? = null,
    val modeOptions: List<ModeOption> = emptyList(),
    val jobAlertEmails: List<String>? = null,
) {
    /// `code` / `icon` / colors feed the trade tiles' category badge
    /// (since 2026-10-12; absent on an older server → plain tile).
    @Serializable data class CategoryOption(val id: Int, val name: String, val code: String? = null, val icon: String? = null, val bgColor: String? = null, val fgColor: String? = null)
    @Serializable data class ModeOption(val value: String, val label: String)
}

@Serializable data class CredentialExpiryBody(val expiresAt: String)
@Serializable data class CredentialExpiryResponse(val document: Document) {
    @Serializable data class Document(val id: Int, val expiresAt: String? = null)
}

@Serializable
data class CompanyOrganizationResponse(val organization: OrganizationProfile, val setup: CompanySetup, val details: CompanyDetails? = null)

/// `GET /api/company/referral` (pro-to-pro — different stats keys from
/// the customer referral).
@Serializable
data class CompanyReferral(val code: String, val link: String, val reward: Reward, val stats: Stats) {
    @Serializable data class Reward(val mode: String, val cents: Int = 0, val bps: Int = 0)
    @Serializable data class Stats(val companiesJoined: Int = 0, val rewardsEarnedCents: Int = 0, val bankedCount: Int = 0, val pendingCents: Int = 0, val nextCreditCents: Int = 0)
}

@Serializable data class QuoteResponse(val quote: Quote)
@Serializable data class StripeLink(val url: String)
@Serializable data class PayoutsReady(val payoutsReady: Boolean = false)
@Serializable data class WithdrawnResponse(val withdrawn: Boolean = false)

@Serializable data class AdvanceBody(val from: String)

/// The advance's 409 when the job had already left the stage the button
/// showed: `{ code: "status_moved", message, job }` — the job is the
/// server's current copy (JobResource), so the screen swaps it in.
@Serializable data class StatusMoved(val code: String? = null, val message: String? = null, val job: Job? = null)

val ApiError.statusMoved: StatusMoved?
    get() = (this as? ApiError.Conflict)
        ?.let { runCatching { JsonCoding.json.decodeFromString<StatusMoved>(it.body.decodeToString()) }.getOrNull() }
        ?.takeIf { it.code == "status_moved" && it.job != null }
/// `day` = that date's rows after the change (a whole-day block replaces
/// its window rows); absent on an older server.
@Serializable data class BlockedDateResponse(val blockedDate: AvailabilityResponse.BlockedDate, val day: List<AvailabilityResponse.BlockedDate>? = null)

/// `StoreQuoteRequest` — the server derives `amount_cents` from the
/// published rate × hours × crew. Encoded with EXPLICIT nulls: a
/// revision must be able to CLEAR the proposed slot (and message) —
/// Laravel's validated() skips absent keys, so an omitted proposal would
/// silently keep the old one (QuoteController::update).
@Serializable
data class QuoteBody(
    val estimatedHours: Double,
    val crewSize: Int,
    val message: String? = null,
    val proposedDate: String? = null,
    val proposedWindow: String? = null,
    val lineItems: List<QuoteLineBody>? = null,
    val pricingType: String? = null,
    val exclusions: String? = null,
    val estimatedDays: Int? = null,
    val validUntil: String? = null,
)

/// A line the app sends; the server computes its amount.
@Serializable
data class QuoteLineBody(val type: String, val description: String, val quantity: Double, val unitCents: Int)

/// `POST /api/company/jobs/{job}/change-orders`. `materials` = bill the
/// Material lines at cost, outside commission (only sent true when the
/// change has a positive material line). A null note is omitted.
@Serializable
data class ChangeOrderBody(
    val label: String,
    val note: String? = null,
    val lineItems: List<QuoteLineBody>,
    val materials: Boolean,
)

@Serializable data class ProfilePhotoResponse(val photoUrl: String? = null)

/// `GET/POST /api/company/jobs/{job}/assignment` — the dispatcher's
/// picker. Members arrive auto-pickable first (field techs with a
/// photo), then assignable office staff, then the unassignable — each
/// group in suggested-fairness order (fewest open jobs, longest since
/// last assignment). Accepting a quote already auto-assigns that head,
/// so the picker is mostly for reassigning. A quote prices a crew
/// (`crewSize`): the job is staffed with exactly that many, lead first
/// (`crewUserIds`) — both absent on an older server.
@Serializable
data class AssignmentRoster(
    val assignedUserId: Int? = null,
    val members: List<RosterMember> = emptyList(),
    val crewUserIds: List<Int> = emptyList(),
    val crewSize: Int? = null,
)

@Serializable
data class RosterMember(
    val id: Int,
    val name: String,
    val photoUrl: String? = null,
    val assignable: Boolean = false,
    val needsPhoto: Boolean = false,
    val openJobs: Int = 0,
    val assigned: Boolean = false,
    /// Office staff (false) are skipped by automatic picks but can still
    /// be chosen by hand. Defaults on for an older server.
    val takesJobs: Boolean = true,
    /// Server-computed `assignable && takes_jobs`; absent on an older
    /// server, where it falls back to that same rule.
    val autoPickable: Boolean? = null,
    /// Booked off for the job's slot — auto-assignment skips them, but a
    /// dispatcher can still pick them by hand ("Off that day").
    val off: Boolean = false,
    /// Already on another job (ZiVETT or own) overlapping this one's slot
    /// (2026-11-12) — never auto-picked, still pickable by hand ("Busy
    /// then"). Absent on an older server.
    val busy: List<BusyBooking> = emptyList(),
    /// Deactivated or removed since being put on the crew (2026-11-15): shown
    /// picked with "Tap to take them off", never assignable.
    val inactive: Boolean = false,
    val lead: Boolean = false,
) {
    /// Who "Auto-assign next" (and acceptance) may pick.
    val isAutoPickable: Boolean get() = autoPickable ?: (assignable && takesJobs)
}

/// The picker's head: the first field tech who isn't already on the job.
fun AssignmentRoster.nextUp(): RosterMember? = members.firstOrNull { it.isAutoPickable && !it.assigned }

/// Nobody could be assigned at all — almost always nobody has a photo yet.
val AssignmentRoster.nobodyAssignable: Boolean get() = members.none { it.assignable }

/// Photos exist, but everyone who has one is marked as office staff — so
/// acceptance assigned nobody and "Auto-assign next" has no one to offer.
/// Not "nobody auto-pickable": a team that's all off or busy that slot does
/// take jobs — the badges say why (web `CrewPickerModal`).
val AssignmentRoster.noFieldTechs: Boolean get() = members.any { it.assignable } && members.none { it.assignable && it.takesJobs }

/// Fewer teammates have a photo than the quote's crew needs — the crew
/// can't be completed until someone adds one.
fun AssignmentRoster.tooFewAssignable(crewSize: Int): Boolean = members.count { it.assignable } < crewSize

/// "Auto-pick the crew/the rest": fills the open slots after `selection`
/// with field techs in roster (fairness) order.
fun AssignmentRoster.autoPick(selection: List<Int>, crewSize: Int): List<Int> =
    selection + members.filter { it.isAutoPickable && it.id !in selection }.take(maxOf(0, crewSize - selection.size)).map { it.id }

/// Whether auto-pick has anyone left to add.
fun AssignmentRoster.canAutoPick(selection: List<Int>, crewSize: Int): Boolean =
    selection.size < crewSize && members.any { it.isAutoPickable && it.id !in selection }

/// The crew picker's tap: off if picked, else on while there's room. The
/// first id picked leads.
fun List<Int>.togglingCrew(id: Int, crewSize: Int): List<Int> = when {
    id in this -> this - id
    size < crewSize -> this + id
    else -> this
}

/// `POST .../assignment` body — the whole crew, lead first, exactly
/// `crew_size` ids.
@Serializable data class CrewBody(val userIds: List<Int>)

@Serializable data class AssignmentResult(val job: Job, val members: List<RosterMember> = emptyList())

/// `updateDetails` body.
@Serializable
data class DetailsBody(
    val categoryIds: List<Int>? = null,
    @Serializable(with = PhpRatesSerializer::class) val categoryRates: Map<String, Int>? = null,
    val serviceRadiusKm: Int? = null,
    val availabilityModes: List<String>? = null,
    val workingDays: List<Int>? = null,
    val jobAlertEmails: List<String>? = null,
)

object CompanyEndpoints {
    fun dashboard() = ApiRequest.get<CompanyDashboard>("api/company/dashboard")

    fun opportunities() = ApiRequest.get<OpportunitiesResponse>("api/company/opportunities")
    // Direct opportunity accept is retired server-side (410) — quoting is
    // the only path onto a job. Don't reintroduce an accept endpoint.
    fun decline(jobId: Int) = ApiRequest.empty(Method.POST, "api/company/opportunities/$jobId/decline")
    fun quote(jobId: Int, body: QuoteBody) = ApiRequest.json<QuoteResponse, QuoteBody>(Method.POST, "api/company/opportunities/$jobId/quote", body, coder = JsonCoding.explicitNulls)

    fun quotes() = ApiRequest.get<CompanyQuotesResponse>("api/company/quotes")
    fun updateQuote(id: Int, body: QuoteBody) = ApiRequest.json<QuoteResponse, QuoteBody>(Method.PATCH, "api/company/quotes/$id", body, coder = JsonCoding.explicitNulls)
    fun withdrawQuote(id: Int) = ApiRequest.empty(Method.DELETE, "api/company/quotes/$id")

    fun jobs() = ApiRequest.get<JobsResponse>("api/company/jobs")
    fun job(id: Int) = ApiRequest.get<JobResponse>("api/company/jobs/$id")
    /// Advances to the NEXT stage server-side. `from` is the status the
    /// button was showing (a JobStatus wire value): a double tap, or a
    /// retry on bad signal, then 409s `status_moved` instead of moving the
    /// job two stages (see `ApiError.statusMoved`).
    fun advance(jobId: Int, from: String) = ApiRequest.post<JobResponse, AdvanceBody>("api/company/jobs/$jobId/advance", AdvanceBody(from))
    fun assignment(jobId: Int) = ApiRequest.get<AssignmentRoster>("api/company/jobs/$jobId/assignment")
    fun assign(jobId: Int, userIds: List<Int>) = ApiRequest.post<AssignmentResult, CrewBody>("api/company/jobs/$jobId/assignment", CrewBody(userIds))
    /// "Start job" (org admins): confirms the crew — exactly `crew_size`
    /// ids, lead first — and stamps `dispatched_at`. Same reply as assign.
    fun start(jobId: Int, userIds: List<Int>) = ApiRequest.post<AssignmentResult, CrewBody>("api/company/jobs/$jobId/start", CrewBody(userIds))
    fun withdraw(jobId: Int) = ApiRequest.post<WithdrawnResponse>("api/company/jobs/$jobId/withdraw")
    fun reportLocation(jobId: Int, lat: Double, lng: Double) = ApiRequest.empty(Method.POST, "api/company/jobs/$jobId/location", mapOf("lat" to lat, "lng" to lng))
    fun invoiceJob(jobId: Int) = ApiRequest.post<InvoiceResponse>("api/company/jobs/$jobId/invoice")
    /// Itemized change order: the server computes every line's amount and
    /// the total, and decides whether it applies now or waits for the booker.
    fun changeOrder(jobId: Int, body: ChangeOrderBody) =
        ApiRequest.post<ChangeOrderResponse, ChangeOrderBody>("api/company/jobs/$jobId/change-orders", body)
    fun report(jobId: Int, kind: String, body: String) = ApiRequest.post<DisputeResponse, Map<String, String>>("api/company/jobs/$jobId/report", mapOf("kind" to kind, "body" to body))
    /// `peek` (`?peek=1`) reads the same thread without marking anything
    /// read: the job page's "From messages", never the thread screen.
    fun conversation(jobId: Int, peek: Boolean = false) = ApiRequest.get<ConversationResponse>("api/company/jobs/$jobId/conversation", query = if (peek) listOf("peek" to "1") else emptyList())
    fun sendMessage(jobId: Int, body: String, attachments: List<PreparedMedia> = emptyList()) = MessageSend.request("api/company/jobs/$jobId/conversation/messages", body, attachments)
    fun blockUser(jobId: Int, userId: Int) = ApiRequest.post<BlockResponse, Map<String, Int>>("api/company/jobs/$jobId/conversation/block", mapOf("user_id" to userId))
    fun unblockUser(jobId: Int, userId: Int) = ApiRequest.delete<BlockResponse>("api/company/jobs/$jobId/conversation/block/$userId")
    /// `after` (a point id) returns only the newer points.
    fun location(jobId: Int, after: Int? = null) = ApiRequest.get<JobLocation>("api/company/jobs/$jobId/location", query = listOfNotNull(after?.let { "after" to it.toString() }))
    /// `kind` is `before` or `after` (evidence photos).
    fun uploadPhotos(jobId: Int, kind: String, photos: List<PreparedMedia>): ApiRequest<PhotosResponse> {
        val form = MultipartForm()
        form.addField("kind", kind)
        PreparedMedia.append(form, "photos", photos)
        return ApiRequest.multipart("api/company/jobs/$jobId/photos", form)
    }
    fun deletePhoto(id: Int) = ApiRequest.empty(Method.DELETE, "api/company/photos/$id")

    fun invoices() = ApiRequest.get<InvoicesResponse>("api/company/invoices")
    fun invoice(id: Int) = ApiRequest.get<InvoiceResponse>("api/company/invoices/$id")
    fun payouts() = ApiRequest.get<PayoutsResponse>("api/company/payouts")
    /// `return_to: "app"` — Stripe's hosted onboarding then returns the
    /// browser to `/app/stripe-return`, which opens the app (App Link, or
    /// the page's `zivett://stripe-return` button) instead of stranding
    /// the pro on the web dashboard. Older servers ignore the key.
    fun stripeOnboardingLink() = ApiRequest.post<StripeLink, Map<String, String>>("api/company/stripe/onboarding-link", mapOf("return_to" to "app"))
    fun refreshStripeStatus() = ApiRequest.post<PayoutsReady>("api/company/stripe/refresh-status")

    fun availability() = ApiRequest.get<AvailabilityResponse>("api/company/availability")
    /// `window` null = the whole day.
    fun blockDate(date: String, window: String? = null) = ApiRequest.post<BlockedDateResponse, BlockDateBody>("api/company/availability/blocked-dates", BlockDateBody(date, window))
    fun unblockDate(id: Int) = ApiRequest.empty(Method.DELETE, "api/company/availability/blocked-dates/$id")
    /// Weekly window blocks + the per-window cap (org admins). Both keys
    /// always sent — null clears.
    fun updateAvailability(body: AvailabilitySettingsBody) = ApiRequest.json<AvailabilitySettingsResponse, AvailabilitySettingsBody>(Method.PATCH, "api/company/availability", body, coder = JsonCoding.explicitNulls)
    fun monthCalendar(month: String? = null) = ApiRequest.get<CompanyCalendar>("api/company/calendar", month?.let { listOf("month" to it) } ?: emptyList())
    /// The Monday–Sunday week around `day` (Y-m-d).
    fun weekCalendar(day: String) = ApiRequest.get<CompanyCalendar>("api/company/calendar", listOf("week" to day))
    /// `days` (1–14) from `start` (Y-m-d) — the List view's fortnight.
    /// The quote page's context; the app reads only the emergency fee.
    fun quoteContext(code: String) = ApiRequest.get<QuoteContextLite>("api/company/opportunities/$code/quote-context")
    fun rangeCalendar(start: String, days: Int) = ApiRequest.get<CompanyCalendar>("api/company/calendar", listOf("start" to start, "days" to days.coerceIn(1, 14).toString()))
    /// Admins for anyone; a member only for themselves (else 403).
    fun addTimeOff(userId: Int, date: String, window: String? = null) = ApiRequest.post<TimeOffResponse, TimeOffBody>("api/company/time-off", TimeOffBody(userId, date, window))
    fun removeTimeOff(id: Int) = ApiRequest.empty(Method.DELETE, "api/company/time-off/$id")

    /// Moving a confirmed visit (org admins of the assigned company).
    fun rescheduleSlots(jobId: Int) = ApiRequest.get<RescheduleSlots>("api/company/jobs/$jobId/reschedule/slots")
    fun reschedule(jobId: Int, body: RescheduleBody) = ApiRequest.post<JobResponse, RescheduleBody>("api/company/jobs/$jobId/reschedule", body)
    fun withdrawReschedule(jobId: Int) = ApiRequest.delete<JobResponse>("api/company/jobs/$jobId/reschedule")

    fun passport() = ApiRequest.get<PassportResponse>("api/company/passport")
    fun organization() = ApiRequest.get<CompanyOrganizationResponse>("api/company/organization")
    fun updateOrganization(body: Map<String, String?>) = ApiRequest.json<CompanyOrganizationResponse, Map<String, String?>>(Method.PATCH, "api/company/organization", body, coder = JsonCoding.explicitNulls)
    fun submitOrganization() = ApiRequest.post<CompanyOrganizationResponse>("api/company/organization/submit")
    /// Working days alone — `null` (every day) must reach the server as an
    /// explicit null, which `DetailsBody`'s coder would drop.
    fun updateWorkingDays(days: List<Int>?) = ApiRequest.empty(
        Method.PATCH, "api/company/organization/details",
        buildJsonObject { put("working_days", days?.let { list -> kotlinx.serialization.json.JsonArray(list.map { kotlinx.serialization.json.JsonPrimitive(it) }) } ?: kotlinx.serialization.json.JsonNull) }.toString().toByteArray(),
    )
    fun updateDetails(body: DetailsBody) = ApiRequest.patch<CompanyOrganizationResponse, DetailsBody>("api/company/organization/details", body)
    /// One trade's rate, changed in place from the quote composer (org
    /// admins; 404 if the org doesn't work in that trade; 422 outside
    /// $10–$1,000). Returns the whole refreshed rate map.
    fun updateRate(categoryId: Int, hourlyRateCents: Int) = ApiRequest.patch<RatesResponse, RateBody>("api/company/rates/$categoryId", RateBody(hourlyRateCents))
    fun uploadCredential(kind: String, fileName: String, mimeType: String, data: ByteArray, expiresAt: String?): ApiRequest<Unit> {
        val form = MultipartForm()
        form.addField("kind", kind)
        if (expiresAt != null) form.addField("expires_at", expiresAt)
        form.addFile("file", fileName, mimeType, data)
        return ApiRequest.empty(Method.POST, "api/company/credentials", form.body(), form.contentType)
    }

    /// Dates an already-uploaded document (`YYYY-MM-DD`, after today). An
    /// APPROVED document that already has a date 422s: renewing it is a
    /// re-upload.
    fun setCredentialExpiry(documentId: Int, expiresAt: String) =
        ApiRequest.patch<CredentialExpiryResponse, CredentialExpiryBody>("api/company/credentials/$documentId/expiry", CredentialExpiryBody(expiresAt))

    /// The uploaded document's bytes (`Storage::download` stream) — the
    /// pro checking what they submitted.
    fun downloadCredential(documentId: Int) = ApiRequest.bytes("api/company/credentials/$documentId/download")

    /// The member's own profile photo — required before they can be
    /// assigned jobs (bookers see the face).
    fun uploadProfilePhoto(jpeg: ByteArray): ApiRequest<ProfilePhotoResponse> {
        val form = MultipartForm()
        form.addFile("photo", "photo.jpg", "image/jpeg", jpeg)
        return ApiRequest.multipart("api/company/profile/photo", form)
    }
    fun deleteProfilePhoto() = ApiRequest.delete<ProfilePhotoResponse>("api/company/profile/photo")

    /// Admin-on-behalf teammate photo (`storeForMember`) — how a
    /// dispatcher unblocks a "needs photo" member from the roster.
    fun uploadMemberPhoto(userId: Int, jpeg: ByteArray): ApiRequest<ProfilePhotoResponse> {
        val form = MultipartForm()
        form.addFile("photo", "photo.jpg", "image/jpeg", jpeg)
        return ApiRequest.multipart("api/company/team/$userId/photo", form)
    }

    fun uploadLogo(jpeg: ByteArray): ApiRequest<LogoResponse> {
        // The server's multipart field is `file` (OrganizationLogoController).
        val form = MultipartForm()
        form.addFile("file", "logo.jpg", "image/jpeg", jpeg)
        return ApiRequest.multipart("api/company/organization/logo", form)
    }
    fun deleteLogo() = ApiRequest.delete<LogoResponse>("api/company/organization/logo")

    // The `/subscription` and org `/billing/*` endpoints are deliberately
    // NOT in the app client, reads included. App Review rejected the iOS
    // plan shelf (3.1.1, 2026-09-15) and then the read-only Membership
    // screen that replaced it (3.1.3(b), 2026-09-21: showing a plan
    // bought elsewhere requires offering it through In-App Purchase);
    // Android mirrors it. Memberships live on the web account only —
    // see PARITY.md.

    fun referral() = ApiRequest.get<CompanyReferral>("api/company/referral")
    fun profile() = ApiRequest.get<CustomerProfile>("api/company/profile")
    fun updateProfile(body: UpdateProfileBody) = ApiRequest.patch<CustomerProfile, UpdateProfileBody>("api/company/profile", body)
    fun updatePreferences(email: Map<String, Boolean>?, sms: Boolean?) = ApiRequest.patch<CustomerProfile, PreferencesBody>("api/company/profile/notifications", PreferencesBody(email, sms))

    fun team() = ApiRequest.get<Team>("api/company/team")
    fun invite(email: String) = ApiRequest.empty(Method.POST, "api/company/team/invitations", mapOf("email" to email))
    fun revoke(invitationId: Int) = ApiRequest.empty(Method.DELETE, "api/company/team/invitations/$invitationId")
    fun updateMember(id: Int, body: MemberBody) = ApiRequest.patch<MemberResponse, MemberBody>("api/company/team/members/$id", body)
    /// "Remove from team" — 204; 422 naming the open jobs whose crew they're still on.
    fun removeMember(id: Int) = ApiRequest.empty(ApiRequest.Method.DELETE, "api/company/team/members/$id")
}

/// `GET api/company/opportunities/{code}/quote-context`, the part the app
/// uses: an emergency visit's fee, billed on top of the quote.
@Serializable
data class QuoteContextLite(val emergencyFeeCents: Int = 0)
