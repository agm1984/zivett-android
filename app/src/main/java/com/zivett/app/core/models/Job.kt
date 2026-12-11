@file:UseSerializers(LaravelInstantSerializer::class)

package com.zivett.app.core.models

import com.zivett.app.core.media.MediaAttachment
import com.zivett.app.core.media.MediaItem
import com.zivett.app.core.media.PreparedMedia
import com.zivett.app.core.network.ApiRequest
import com.zivett.app.core.network.MultipartForm
import com.zivett.app.core.chat.EmojiCatalog
import com.zivett.app.core.network.LaravelInstantSerializer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant

/// Mirrors `App\Enums\JobStatus`.
@Serializable
enum class JobStatus(val wire: String, val label: String) {
    @SerialName("submitted") SUBMITTED("submitted", "Submitted"),
    @SerialName("matched") MATCHED("matched", "Matched"),
    @SerialName("accepted") ACCEPTED("accepted", "Accepted"),
    @SerialName("en_route") EN_ROUTE("en_route", "On the way"),
    @SerialName("arrived") ARRIVED("arrived", "Arrived"),
    @SerialName("in_progress") IN_PROGRESS("in_progress", "In progress"),
    @SerialName("completed") COMPLETED("completed", "Completed"),
    @SerialName("invoiced") INVOICED("invoiced", "Invoiced"),
    @SerialName("warranty_active") WARRANTY_ACTIVE("warranty_active", "Under warranty"),
    @SerialName("warranty_expired") WARRANTY_EXPIRED("warranty_expired", "Warranty ended"),
    @SerialName("cancelled") CANCELLED("cancelled", "Cancelled");

    val isSettled: Boolean get() = this in settled

    companion object {
        /// `JobStatus::timeline()` — the happy path in order.
        val timeline: List<JobStatus> = listOf(SUBMITTED, MATCHED, ACCEPTED, EN_ROUTE, ARRIVED, IN_PROGRESS, COMPLETED, INVOICED, WARRANTY_ACTIVE)

        /// `JobStatus::settled()`.
        val settled: Set<JobStatus> = setOf(COMPLETED, INVOICED, WARRANTY_ACTIVE, WARRANTY_EXPIRED, CANCELLED)

        /// `JobStatus::customerCancellable()`.
        val customerCancellable: Set<JobStatus> = setOf(SUBMITTED, MATCHED, ACCEPTED, EN_ROUTE, ARRIVED, IN_PROGRESS)

        /// `JobStatus::reviewable()`. RATE, THEN PAY (2026-11-17): rating
        /// is the first step of the Pay & close sheet on an invoiced job,
        /// and the review card takes over once it's closed. A review never
        /// pays — the server holds one written before payment until the
        /// job closes.
        val reviewable: Set<JobStatus> = setOf(INVOICED, WARRANTY_ACTIVE, WARRANTY_EXPIRED)
        val closed: Set<JobStatus> = setOf(WARRANTY_ACTIVE, WARRANTY_EXPIRED)
    }
}

@Serializable
enum class QuoteStatus {
    @SerialName("pending") PENDING,
    @SerialName("accepted") ACCEPTED,
    @SerialName("declined") DECLINED,
}

/// A category as it appears on a job (`JobResource.category`).
@Serializable
data class JobCategory(
    val id: Int,
    val code: String? = null,
    val slug: String? = null,
    val name: String,
    val bgColor: String? = null,
    val fgColor: String? = null,
    val icon: String? = null,
)

/// The company on a job/quote (`Organization::ratingSummary()` + plan).
@Serializable
data class CompanySummary(
    val id: Int? = null,
    val name: String,
    /// 'pro' | 'elite' | null — the PRO/ELITE chip beside the name and the
    /// tier word in the pro line (`ZPlanTag`, `proLine`). Pulled for store
    /// review 2026-09-21, restored 2026-10-14 once plans sold in-app.
    val plan: String? = null,
    val rating: Double? = null,
    val count: Int? = null,
    val verification: List<Verification>? = null,
) {
    @Serializable
    data class Verification(
        val key: String,
        val label: String,
        val status: String,
        val verifiedAt: String? = null,
        val expiresAt: String? = null,
    )

    val initials: String get() = initialsOf(name)
}

/// `QuoteResource`.
/// `QuoteResource.line_items`: the server computes every amount.
@Serializable
data class QuoteLine(
    val type: String,
    val description: String,
    val quantity: Double,
    val unitCents: Int,
    val amountCents: Int,
)

@Serializable
data class Quote(
    val id: Int,
    val amountCents: Int,
    val hourlyRateCents: Int? = null,
    val estimatedHours: Double? = null,
    val crewSize: Int? = null,
    /// The itemized price; null on quotes sent before line items.
    val lineItems: List<QuoteLine>? = null,
    val pricingType: String? = null,
    val estimatedDays: Int? = null,
    val exclusions: String? = null,
    val validUntil: String? = null,
    val expired: Boolean? = null,
    val proposedDate: String? = null,
    val proposedWindow: String? = null,
    val message: String? = null,
    val status: QuoteStatus,
    val company: CompanySummary? = null,
    val authorizationPreview: AuthorizationPreview? = null,
    /// Company-side lists load the quote's job.
    val job: QuoteJob? = null,
    val createdAt: Instant? = null,
    /// When a settled quote was accepted/declined; null while pending (and
    /// on older servers).
    val decidedAt: Instant? = null,
    /// Company-side only: the teammate who sent it (2026-10-29, additive).
    val submittedBy: Submitter? = null,
) {
    @Serializable data class Submitter(val id: Int, val name: String)

    /// `Payments::bookerBreakdown()`.
    @Serializable
    data class AuthorizationPreview(
        val subtotalCents: Int? = null,
        val feeCents: Int? = null,
        val gstBps: Int? = null,
        val gstCents: Int? = null,
        val pstBps: Int? = null,
        val pstCents: Int? = null,
        val referralCreditCents: Int? = null,
        val totalCents: Int? = null,
        /// An emergency's fee, billed on top of the quote (2026-11-24).
        val emergencyFeeCents: Int? = null,
    )
}

/// `JobPhotoResource`.
@Serializable
data class JobPhoto(
    val id: Int,
    val kind: String,
    val url: String,
    val thumbUrl: String? = null,
    val mine: Boolean = false,
    val createdAt: Instant? = null,
    /// "image" | "video" (2026-12-08); missing reads as a photo. A
    /// video's `thumb_url` is its poster, null when none was sent.
    val media: String = MediaItem.IMAGE,
    val durationSeconds: Int? = null,
) {
    val isVideo: Boolean get() = media == MediaItem.VIDEO
    fun mediaItem(caption: String? = null) =
        MediaItem("photo-$id", url, thumbUrl, isVideo, durationSeconds, caption = caption)
}

/// `ChangeOrderResource`.
@Serializable
/// Itemized since 2026-11-11: `line_items` are the quote's row shape
/// (amounts server-computed, credits negative); null on an older one-line
/// change, which reads as label + amount. Every newer field defaults so an
/// older server still decodes.
data class ChangeOrder(
    val id: Int,
    val label: String? = null,
    /// Why, in the pro's words; the booker reads it before approving.
    val note: String? = null,
    val lineItems: List<QuoteLine>? = null,
    val amountCents: Int,
    /// Material lines bill at cost, outside commission.
    val materials: Boolean = false,
    /// Applied without asking the booker (a credit, or small enough).
    val autoApproved: Boolean = false,
    val status: String,
    val decidedAt: Instant? = null,
    val createdAt: Instant? = null,
) {
    val isProposed: Boolean get() = status == "proposed"
    val isApproved: Boolean get() = status == "approved"
    val isCredit: Boolean get() = amountCents < 0
}

/// `ReviewResource`.
@Serializable
data class Review(
    val id: Int,
    val rating: Int,
    val comment: String? = null,
    val reviewer: String? = null,
    val createdAt: Instant? = null,
)

/// `DisputeResource` — warranty claims and reports share the table.
/// `body` rides only for the case's author (the other party sees that a
/// case exists and its kind, never the words), so it's absent otherwise.
@Serializable
data class Dispute(
    val id: Int,
    val code: String? = null,
    val kind: String,
    val status: String,
    val body: String? = null,
    /// The signed-in user (or their org) opened it. Absent on older servers.
    val mine: Boolean = false,
    val resolution: String? = null,
    val createdAt: Instant? = null,
    val resolvedAt: Instant? = null,
)

/// Category-intake snapshot shown as chips.
@Serializable
data class IntakeAnswer(
    val type: String? = null,
    val prompt: String,
    val answers: List<String> = emptyList(),
)

/// `JobResource` — the full shape; list endpoints omit `whenLoaded`
/// sections, so everything relational is optional.
@Serializable
data class Job(
    val id: Int,
    /// Null on jobs minted before codes existed — never assume one.
    val code: String? = null,
    val title: String,
    val issue: String? = null,
    val intakeAnswers: List<IntakeAnswer>? = null,
    val address: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val accessNotes: String? = null,
    val mode: String? = null,
    val urgency: String? = null,
    val scheduledDate: String? = null,
    val scheduledWindow: String? = null,
    /// The company's planned arrival inside the agreed window ("09:30"),
    /// set by its dispatcher (2026-11-12); null = any time in the window.
    val arrivalTime: String? = null,
    val availabilityWindows: List<AvailabilityWindow>? = null,
    val status: JobStatus,
    val estimateMin: Int? = null,
    val estimateMax: Int? = null,
    val category: JobCategory,
    val warrantyEndsAt: Instant? = null,
    val closedAt: Instant? = null,
    val autoCloseAt: Instant? = null,
    val cancellationFeeCents: Int? = null,
    /// The free cancel window after acceptance (`Cancellation::freeUntil`):
    /// "Free to cancel until ...". Null once it's over or never applied.
    val freeCancelUntil: Instant? = null,
    /// Accepted and the pro never set off (the progress SLA's escalation):
    /// cancelling is free. Absent on an older server.
    val stalled: Boolean = false,
    val unit: String? = null,
    val company: CompanySummary? = null,
    val review: Review? = null,
    val photos: List<JobPhoto>? = null,
    val disputes: List<Dispute>? = null,
    val invoice: Invoice? = null,
    val quotes: List<Quote>? = null,
    val quotesReleasedAt: Instant? = null,
    /// Booker payloads while unquoted: how many matched pros were
    /// notified. Absent = zero supply, which stays generic in copy.
    val matchedPros: Int? = null,
    val changeOrders: List<ChangeOrder>? = null,
    /// Assigned company only: how much more a change can add and still
    /// apply without the booker's say. Absent = nothing auto-applies.
    val changeOrderAutoLeftCents: Int? = null,
    val createdAt: Instant? = null,
    /// Opportunities feed only: company pin → job pin.
    val distanceKm: Double? = null,
    /// Opportunities feed only: the booker's windows against this
    /// company's live calendar.
    val companyWindows: List<CompanyWindow>? = null,
    val tenant: String? = null,
    val bookerType: String? = null,
    /// Feed-only: the booker is a Business Premium org — pinned first,
    /// with a Priority badge.
    val priority: Boolean? = null,
    val bookerPlan: String? = null,
    val property: PropertyRef? = null,
    /// Company viewers get the booker's name.
    val customer: CustomerRef? = null,
    /// The tech who shows up; null until the company assigns one. On a
    /// crew job this is the LEAD.
    val assignedTech: AssignedTech? = null,
    /// How many techs the accepted quote priced — only once a company is
    /// assigned; absent means one.
    val crewSize: Int? = null,
    /// Everyone coming, lead first. Absent on an older server, where
    /// `assignedTech` is the whole crew.
    val crew: List<AssignedTech>? = null,
    /// When an org admin STARTED the job (confirmed who's going). Until
    /// then nobody can mark it en route.
    val dispatchedAt: Instant? = null,
    /// The pro's pending ask to move the confirmed visit (both sides,
    /// accepted jobs only); null/absent when there is none.
    val rescheduleRequest: RescheduleRequest? = null,
) {
    /// Whether this job is assigned to the given user (a company member
    /// checking "is this one mine") — any crew member works it like the lead.
    fun isAssigned(to: Int?): Boolean = to != null && (crew.orEmpty().any { it.id == to } || assignedTech?.id == to)

    /// The crew as shown, lead first.
    val crewMembers: List<AssignedTech> get() = crew ?: listOfNotNull(assignedTech)

    /// `crewMissing` (lib/jobs.js): techs still to assign before the
    /// server lets the job go en route.
    val crewMissing: Int get() = maxOf(0, (crewSize ?: 1) - crewMembers.size)

    val pendingQuotes: List<Quote> get() = (quotes ?: emptyList()).filter { it.status == QuoteStatus.PENDING }
    val acceptedQuote: Quote? get() = (quotes ?: emptyList()).firstOrNull { it.status == QuoteStatus.ACCEPTED }
    val isCancellable: Boolean get() = status in JobStatus.customerCancellable
    val isReviewable: Boolean get() = status in JobStatus.reviewable && company != null
    /// The review CARD — closed jobs; an unpaid one rates in the pay sheet.
    val showsReviewCard: Boolean get() = isReviewable && status in JobStatus.closed
    val headline: String get() = listOfNotNull(code, address).joinToString(" · ")
    /// `customer.name` — only serialized for company viewers.
    val customerName: String? get() = customer?.name
}

/// The team member a won job is assigned to (`JobResource.assigned_tech`)
/// — photo + abbreviated name, the booker-trust card.
@Serializable
data class AssignedTech(val id: Int, val name: String, val photoUrl: String? = null)

@Serializable
data class PropertyRef(val id: Int, val name: String)

@Serializable
data class CustomerRef(
    val name: String,
    /// Only for the ASSIGNED company while the job is accepted →
    /// warranty_active (2026-10-29) — the tap-to-call link.
    val phone: String? = null,
)

@Serializable
data class AvailabilityWindow(val date: String, val window: String)

/// A booker-offered window annotated against this company's calendar
/// (`Scheduling::windowsFor`).
@Serializable
data class CompanyWindow(val date: String, val window: String, val available: Boolean = true, val booked: Int = 0)

/// `InvoiceResource` (customer side — no commission fields).
@Serializable
data class Invoice(
    val id: Int,
    val number: String? = null,
    val lineItems: List<LineItem>? = null,
    val totalCents: Int,
    val customerFeeBps: Int? = null,
    val customerFeeCents: Int? = null,
    /// The server's name for the booker-side fee, when it sends one —
    /// see `feeLabel`.
    val customerFeeLabel: String? = null,
    val gstBps: Int? = null,
    val gstCents: Int? = null,
    val customerFeeGstCents: Int? = null,
    val gstNumber: String? = null,
    val pstBps: Int? = null,
    val pstCents: Int? = null,
    val tipCents: Int? = null,
    val referralCreditCents: Int? = null,
    val customerTotalCents: Int? = null,
    val refundedCents: Int? = null,
    val status: String? = null,
    val issuedAt: Instant? = null,
    val dueAt: Instant? = null,
    val paidAt: Instant? = null,
    // Company/admin-side economics (absent for bookers).
    val commissionRateBps: Int? = null,
    val commissionCents: Int? = null,
    val trustFeeBps: Int? = null,
    val trustFeeCents: Int? = null,
    val companyReferralCreditCents: Int? = null,
    val netCents: Int? = null,
    /// The monthly payout account fee this invoice's payout carried. Not
    /// included in `netCents`.
    val connectFeeCents: Int = 0,
    val job: JobSummary? = null,
    val detail: Detail? = null,
) {
    @Serializable
    data class LineItem(val label: String, val amount: Int)

    @Serializable
    data class JobSummary(
        val id: Int,
        val code: String? = null,
        val title: String,
        val company: String? = null,
        /// Company viewers see the booker's name.
        val customer: String? = null,
        /// Booker surfaces: has the job been rated? (rate, then pay)
        val reviewed: Boolean? = null,
    )

    @Serializable
    data class Detail(
        // Null on platform-issued documents (cancellation fees).
        val company: Company? = null,
        val billedTo: BilledTo,
        val job: JobInfo,
    ) {
        /// Name + logo only — the invoice letterhead is ZiVETT's, and the
        /// pro's phone/address deliberately don't appear on the document.
        @Serializable
        data class Company(val name: String, val logoUrl: String? = null)

        @Serializable
        data class BilledTo(val name: String? = null, val attention: String? = null, val address: String? = null, val unit: String? = null)

        @Serializable
        data class JobInfo(val id: Int, val code: String? = null, val title: String, val category: String? = null, val completedAt: Instant? = null)
    }

    val amountDueCents: Int get() = customerTotalCents ?: totalCents

    /// What every surface calls the booker-side fee. The server's label
    /// wins when present (an invoice issued under an older fee can name
    /// itself); otherwise today's name — it was renamed from "Booking &
    /// support fee", which the invoice screen and PDF still printed.
    val feeLabel: String get() = customerFeeLabel?.takeIf { it.isNotBlank() } ?: "Trust & support fee"
    val isPaid: Boolean get() = paidAt != null
}

/// `GET /api/customer/home`.
@Serializable
data class CustomerHome(
    val firstTime: Boolean = false,
    val hasSavedAddress: Boolean = true,
    val activeJobs: List<Job> = emptyList(),
    val warranties: List<Job> = emptyList(),
    val invoicesDue: List<Invoice> = emptyList(),
    val unreadMessages: Int = 0,
    /// `BookingOptions::payload()` — powers the booking launchpad that
    /// fills the screen when nothing else is live.
    val booking: BookingOptions? = null,
) {
    companion object {
        val empty = CustomerHome()
    }
}

/// `GET /api/customer/jobs/{job}/location`.
@Serializable
data class JobLocation(val points: List<Point> = emptyList(), val updatedAt: Instant? = null) {
    @Serializable
    /// `id` rides every point since 2026-11-28 (the live ping names it, and
    /// `?after={id}` returns only newer points); null on an older server.
    data class Point(val lat: Double, val lng: Double, val at: Instant? = null, val id: Int? = null)

    val latest: Point? get() = points.lastOrNull()
}

/// `GET /api/customer/conversations` (and the org-wide
/// `/api/business/conversations`) — rows are keyed by JOB; `id` (the
/// conversation id) is null until someone opens the thread.
@Serializable
data class ConversationSummary(
    val id: Int? = null,
    val unreadCount: Int = 0,
    val lastMessage: String? = null,
    val lastMessageAt: Instant? = null,
    val readOnly: Boolean = false,
    val job: JobRef,
    val company: String? = null,
    val companyPlan: String? = null,
    /// Business inbox only (`/api/business/conversations`): the request's
    /// property name, for grouping.
    val property: String? = null,
) {
    @Serializable
    data class JobRef(val id: Int, val code: String? = null, val title: String, val status: JobStatus, val category: Category? = null) {
        @Serializable
        data class Category(val code: String? = null, val bgColor: String? = null, val fgColor: String? = null, val icon: String? = null)
    }

    val conversationId: Int? get() = id
}

/// `GET /api/customer/jobs/{job}/conversation`.
@Serializable
data class Conversation(
    val id: Int,
    val messages: List<Message> = emptyList(),
    /// The other side of the thread as this viewer sees it — who they
    /// can block, and who they already have. Absent on older servers.
    val participants: List<ConversationParticipant> = emptyList(),
)

/// One person on the other side of a thread (`participants` on the
/// conversation and block/unblock responses).
@Serializable
data class ConversationParticipant(val id: Int, val name: String, val blocked: Boolean = false)

@Serializable
data class Message(
    val id: Int,
    val senderId: Int,
    val sender: String,
    /// "" on a media-only message.
    val body: String = "",
    val mine: Boolean = false,
    val read: Boolean = false,
    val createdAt: Instant? = null,
    /// Who's who in a thread (`App\Support\ThreadMessages`, 2026-10-29):
    /// "Homeowner", "Coastline PM · Property manager", "ZiVETT support".
    /// Absent on older servers.
    val senderLabel: String? = null,
    /// Photos and videos (2026-12-08), `[]` for none. Expiring URLs.
    val attachments: List<MediaAttachment> = emptyList(),
) {
    /// 1 to 3 emoji and no files: drawn large without a bubble.
    val isJumboEmoji: Boolean get() = attachments.isEmpty() && EmojiCatalog.isJumbo(body)

    companion object {
        /// The line above the first bubble of each run from someone else
        /// ("Mike R. · Harbour Plumbing · Tech"); null inside a run and on
        /// your own messages (web `MessageThread.vue` showsSender).
        fun senderLine(messages: List<Message>, index: Int): String? {
            val message = messages[index]
            if (message.mine || messages.getOrNull(index - 1)?.senderId == message.senderId) return null
            return listOfNotNull(message.sender.takeIf { it.isNotBlank() }, message.senderLabel?.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { null }
        }
    }
}

/// `CustomerAddressResource`.
@Serializable
data class CustomerAddress(
    val id: Int,
    val label: String,
    val address: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val pinAdjustedAt: Instant? = null,
    val accessNotes: String? = null,
    val isDefault: Boolean = false,
)

/// `GET /api/customer/profile`.
@Serializable
data class CustomerProfile(
    val profile: Profile,
    val notificationPreferences: List<Preference> = emptyList(),
    val smsEnabled: Boolean = false,
    /// ZiVETT's promotional emails (bookers only; null for pros).
    val marketing: Marketing? = null,
) {
    @Serializable
    data class Marketing(val receives: Boolean = false)

    @Serializable
    data class Profile(
        val firstName: String = "",
        val lastName: String = "",
        /// Derived full name — read-only; edits go through first/last.
        val name: String,
        val email: String,
        val emailVerified: Boolean = false,
        val phone: String? = null,
        val phoneVerified: Boolean = false,
        /// Company members: the face bookers see on assigned jobs —
        /// required to take jobs. Null for customers and businesses.
        val photoUrl: String? = null,
    )

    @Serializable
    data class Preference(val category: String, val label: String, val description: String = "", val email: Boolean = false)
}

/// `GET /api/customer/referral`.
@Serializable
data class Referral(
    val code: String,
    val link: String,
    val rewardCents: Int,
    val discount: Discount,
    val stats: Stats,
) {
    @Serializable
    data class Discount(val mode: String, val cents: Int = 0, val bps: Int = 0, val jobs: Int = 0)

    @Serializable
    data class Stats(val friendsJoined: Int = 0, val rewardsEarnedCents: Int = 0, val bankedCount: Int = 0, val availableCents: Int = 0, val nextCreditCents: Int = 0)
}

/// `GET /api/notifications`.
@Serializable
data class NotificationFeed(val notifications: List<AppNotification> = emptyList(), val unread: Int = 0)

@Serializable
data class AppNotification(
    val id: String,
    val title: String,
    val body: String? = null,
    val routeName: String? = null,
    val routeParams: Map<String, RouteParam>? = null,
    val read: Boolean = false,
    val createdAt: Instant? = null,
) {
    /// The job this notification points at, when it does. The server
    /// sends the job's public CODE (`Z-93U4H3`) as the route param —
    /// never coerce it to Int (`Notify::jobRouteFor`); legacy rows may
    /// still carry a numeric id, which stringifies. The three job routes
    /// (`Notify.php`) are customer.jobs.show / business.requests.show /
    /// company.jobs.show — message notifications reuse them too.
    val jobRef: String?
        get() {
            val route = routeName ?: return null
            if (!(route.startsWith("customer.jobs") || route.startsWith("business.requests") || route.startsWith("company.jobs"))) return null
            return routeParams?.get("id")?.stringValue
        }

    /// Where a tap leads — the job, or a company tab for the non-job
    /// routes (`PushRouting.target`); null = a no-op tap.
    val target: com.zivett.app.core.push.PushTarget?
        get() = com.zivett.app.core.push.PushRouting.target(routeName) { key -> routeParams?.get(key)?.stringValue }
}

/// A route param that may arrive as a number (legacy rows) or a string
/// (the public code).
@Serializable(with = RouteParam.Serializer::class)
data class RouteParam(val stringValue: String, val intValue: Int? = stringValue.toIntOrNull()) {
    object Serializer : KSerializer<RouteParam> {
        override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("RouteParam", PrimitiveKind.STRING)

        override fun deserialize(decoder: Decoder): RouteParam {
            val json = decoder as? JsonDecoder
            if (json != null) {
                val primitive = json.decodeJsonElement().jsonPrimitive
                return RouteParam(primitive.content, primitive.intOrNull)
            }
            return RouteParam(decoder.decodeString())
        }

        override fun serialize(encoder: Encoder, value: RouteParam) {
            encoder.encodeString(value.stringValue)
        }
    }
}

/// `GET /api/customer/booking-options`.
@Serializable
data class BookingOptions(
    val categories: List<Category> = emptyList(),
    val modes: List<Mode> = emptyList(),
    val pricing: List<PriceLine>? = null,
    val warrantyDays: Int? = null,
    /// Already said yes to ZiVETT's offers: the Review screen's box hides.
    val marketingOptedIn: Boolean = false,
    val trustFeeBps: Int? = null,
    val gstBps: Int? = null,
    val pstBps: Int? = null,
    /// Absent in the home payload's copy.
    val addresses: List<CustomerAddress>? = null,
    /// The business variant ships properties instead of addresses.
    val properties: List<Property>? = null,
) {
    @Serializable
    data class Category(
        val id: Int,
        val code: String,
        val slug: String,
        val name: String,
        val blurb: String? = null,
        val bgColor: String? = null,
        val fgColor: String? = null,
        val icon: String? = null,
        val emergencyFeeCents: Int? = null,
        /// The cheapest approved pro's hourly rate for the trade —
        /// the tile's "From $X/hr" line. Null until someone serves it.
        val minHourlyRateCents: Int? = null,
        val imageUrl: String? = null,
        val pstApplicable: Boolean? = null,
        val questions: List<Question> = emptyList(),
    )

    @Serializable
    data class Question(
        val id: Int,
        val prompt: String,
        /// `single` · `multi` · `short` · `description`
        val type: String,
        val options: List<String>? = null,
        val placeholder: String? = null,
    )

    @Serializable
    data class Mode(
        val key: String,
        val tag: String? = null,
        val name: String,
        val desc: String? = null,
        val eta: String? = null,
        val priceNote: String? = null,
    )

    @Serializable
    data class PriceLine(val label: String, val amount: Int)
}

// MARK: - Wrapped list/detail responses

/// `unread_job_ids`: the company Jobs list's jobs whose thread holds an
/// unread booker message ("New message" tags; absent elsewhere).
@Serializable data class JobsResponse(val jobs: List<Job> = emptyList(), val unreadJobIds: List<Int> = emptyList())
@Serializable data class JobResponse(val job: Job)
@Serializable data class InvoicesResponse(val invoices: List<Invoice> = emptyList())
@Serializable data class InvoiceResponse(val invoice: Invoice)
@Serializable data class ConversationsResponse(val conversations: List<ConversationSummary> = emptyList())
@Serializable data class ConversationResponse(val conversation: Conversation)
@Serializable data class AddressesResponse(val addresses: List<CustomerAddress> = emptyList())
@Serializable data class AddressResponse(val address: CustomerAddress)
@Serializable data class MessageResponse(val message: Message)

/// `POST {thread}/messages`: JSON for words alone (what older servers
/// read), multipart once photos or videos ride (`attachments[i]` +
/// `posters[i]` / `durations[i]`; `body` may then be empty).
object MessageSend {
    const val MAX_FILES = 6

    fun request(path: String, body: String, attachments: List<PreparedMedia>): ApiRequest<MessageResponse> {
        if (attachments.isEmpty()) return ApiRequest.post<MessageResponse, Map<String, String>>(path, mapOf("body" to body))
        val form = MultipartForm()
        if (body.isNotEmpty()) form.addField("body", body)
        PreparedMedia.append(form, "attachments", attachments)
        return ApiRequest.multipart(path, form)
    }
}
@Serializable data class BlockResponse(val participants: List<ConversationParticipant> = emptyList())

@Suppress("unused")
private val keepJsonPrimitiveImport: JsonPrimitive? = null
