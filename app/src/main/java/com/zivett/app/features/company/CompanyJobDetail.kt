package com.zivett.app.features.company

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zivett.app.app.Areas
import com.zivett.app.app.CompanyInvoiceRoute
import com.zivett.app.app.ConversationRoute
import com.zivett.app.app.LocalAppEnvironment
import com.zivett.app.app.ProfileRoute
import com.zivett.app.app.TeamRoute
import com.zivett.app.core.Loadable
import com.zivett.app.core.Money
import com.zivett.app.core.models.AssignmentResult
import com.zivett.app.core.models.AssignmentRoster
import com.zivett.app.core.models.ChangeOrderBody
import com.zivett.app.core.models.CompanyEndpoints
import com.zivett.app.core.models.Dispute
import com.zivett.app.core.models.Job
import com.zivett.app.core.models.JobArea
import com.zivett.app.core.models.JobPhoto
import com.zivett.app.core.models.JobStatus
import com.zivett.app.core.models.OrganizationRole
import com.zivett.app.core.network.ApiClient
import com.zivett.app.core.network.ApiError
import com.zivett.app.core.models.statusMoved
import com.zivett.app.core.network.ApiRequest
import com.zivett.app.core.network.userMessage
import com.zivett.app.core.reloaded
import com.zivett.app.design.ZBadge
import com.zivett.app.features.shared.ChangeOrderAudience
import com.zivett.app.features.shared.ChangeOrderLogic
import com.zivett.app.features.shared.ChangeOrderSummary
import com.zivett.app.design.ZBanner
import com.zivett.app.design.ZBody
import com.zivett.app.design.ZBodyStrong
import com.zivett.app.design.ZButton
import com.zivett.app.design.ZButtonStyle
import com.zivett.app.design.ZCaption
import com.zivett.app.design.ZCard
import com.zivett.app.design.ZCheckbox
import com.zivett.app.design.ZChoiceTile
import com.zivett.app.design.ZDivider
import com.zivett.app.design.ZDropdown
import com.zivett.app.design.ZHeadline
import com.zivett.app.design.ZHeroPanel
import com.zivett.app.design.ZIconTile
import com.zivett.app.design.ZLoadable
import com.zivett.app.design.ZMono
import com.zivett.app.design.ZMonoBody
import com.zivett.app.design.ZMonoLarge
import com.zivett.app.design.ZNavRow
import com.zivett.app.design.ZPhotoAvatar
import com.zivett.app.design.ZRadius
import com.zivett.app.design.ZScreen
import com.zivett.app.design.ZSelectableRow
import com.zivett.app.design.ZSheet
import com.zivett.app.design.ZSpacing
import com.zivett.app.design.ZSpinner
import com.zivett.app.design.ZTextAction
import com.zivett.app.design.ZTextArea
import com.zivett.app.design.ZTextField
import com.zivett.app.design.ZTextTone
import com.zivett.app.design.ZTheme
import com.zivett.app.design.ZTitle
import com.zivett.app.design.ZToastBox
import com.zivett.app.design.ZTone
import com.zivett.app.design.ZTopBar
import com.zivett.app.design.ZType
import com.zivett.app.features.customer.jobs.JobPresentation
import com.zivett.app.features.shared.IntakeChips
import com.zivett.app.features.shared.JobStatusBadge
import com.zivett.app.features.shared.JobTrackingMap
import com.zivett.app.features.shared.LiveJobEffect
import com.zivett.app.features.shared.LocalNav
import com.zivett.app.features.shared.PhotoGrid
import com.zivett.app.features.shared.FromMessagesSection
import com.zivett.app.features.shared.MediaPickerState
import com.zivett.app.features.shared.rememberMediaPicker
import com.zivett.app.features.shared.SupportCaseCards
import com.zivett.app.features.shared.TimelineStepper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CompanyJobDetailModel(val jobId: Int, private val client: ApiClient) {
    var state by mutableStateOf<Loadable<Job>>(Loadable.Loading)
    var toast by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    // The crew picker's roster, behind Start job and Reassign (org admins
    // only — the server enforces it). Accepting a quote auto-assigns field
    // techs, so this is mostly confirming or reassigning.
    var roster by mutableStateOf<Loadable<AssignmentRoster>>(Loadable.Loading)

    val job: Job? get() = state.value

    suspend fun load() { state = state.reloaded { client.send(CompanyEndpoints.job(jobId)).job } }

    /// A live ping's refetch; skipped mid-action (the response wins).
    suspend fun refresh() { if (!busy) load() }

    /// Refusals (`not_started`, `not_on_crew`, `crew_incomplete`) carry a
    /// message that says what's missing — it's shown as is.
    /// A 409 `status_moved` (a teammate, or an earlier tap, moved it first)
    /// swaps in the server's copy and says so.
    suspend fun advance() {
        val from = job?.status ?: return
        busy = true
        try {
            state = Loadable.Loaded(client.send(CompanyEndpoints.advance(jobId, from.wire)).job)
        } catch (e: ApiError) {
            e.statusMoved?.job?.let { state = Loadable.Loaded(it) }
            toast = e.userMessage
        } catch (e: Exception) {
            toast = e.userMessage
        } finally { busy = false }
    }

    suspend fun withdraw(): Boolean {
        busy = true
        try { client.send(CompanyEndpoints.withdraw(jobId)); return true } catch (e: Exception) { toast = e.userMessage } finally { busy = false }
        return false
    }

    suspend fun loadRoster() { roster = roster.reloaded { client.send(CompanyEndpoints.assignment(jobId)) } }

    /// Staffs the job: `userIds` is the whole crew, lead first — one id on
    /// a one-tech job.
    suspend fun assign(userIds: List<Int>): Boolean = saveCrew(CompanyEndpoints.assign(jobId, userIds)) != null

    /// "Start job": confirms who's going (exactly the quote's crew, lead
    /// first). Only then can a tech on it mark it en route.
    suspend fun start(userIds: List<Int>): Boolean {
        val job = saveCrew(CompanyEndpoints.start(jobId, userIds)) ?: return false
        toast = CompanyPresentation.startedToast(job.code, userIds.size)
        return true
    }

    private suspend fun saveCrew(request: ApiRequest<AssignmentResult>): Job? {
        busy = true
        try {
            val result = client.send(request)
            state = Loadable.Loaded(result.job)
            roster = Loadable.Loaded(AssignmentRoster(result.job.assignedTech?.id, result.members, result.job.crewMembers.map { it.id }, result.job.crewSize))
            return result.job
        } catch (e: ApiError) { toast = e.first("user_ids") ?: e.first("user_ids.0") ?: e.userMessage } catch (e: Exception) { toast = e.userMessage } finally { busy = false }
        return null
    }

    /// Legacy completed-but-uninvoiced jobs (completion auto-issues now).
    suspend fun sendInvoice() {
        busy = true
        try {
            val invoice = client.send(CompanyEndpoints.invoiceJob(jobId)).invoice
            job?.let { state = Loadable.Loaded(it.copy(invoice = invoice)) }
            toast = "Invoice sent to the booker."
        } catch (e: Exception) { toast = e.userMessage } finally { busy = false }
    }

    /// Before/after photos AND videos (`MediaImport`); `notice` is the
    /// import's refusal for anything it couldn't take.
    suspend fun uploadEvidence(kind: String, photos: List<com.zivett.app.core.media.PreparedMedia>, notice: String? = null) {
        notice?.let { toast = it }
        if (photos.isEmpty()) return
        busy = true
        try {
            val added = client.send(CompanyEndpoints.uploadPhotos(jobId, kind, photos)).photos
            job?.let { state = Loadable.Loaded(it.copy(photos = (it.photos ?: emptyList()) + added)) }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: ApiError) { toast = e.firstUnder("photos") ?: e.userMessage } catch (e: Exception) { toast = e.userMessage } finally {
            com.zivett.app.core.media.MediaImport.discard(photos)
            busy = false
        }
    }

    suspend fun deletePhoto(photo: JobPhoto) {
        runCatching { client.send(CompanyEndpoints.deletePhoto(photo.id)) }
        job?.let { state = Loadable.Loaded(it.copy(photos = it.photos?.filter { p -> p.id != photo.id })) }
    }

    /// Sends an itemized change. Null on success (the change is grafted in and
    /// toasted by what the server decided), else the words to show in the form.
    suspend fun proposeChangeOrder(body: ChangeOrderBody): String? {
        if (busy) return null
        busy = true
        try {
            val order = client.send(CompanyEndpoints.changeOrder(jobId, body)).changeOrder
            job?.let { state = Loadable.Loaded(it.copy(changeOrders = (it.changeOrders ?: emptyList()) + order)) }
            toast = ChangeOrderLogic.sentMessage(order)
            // The allowance left (and anything else the server moved) comes back on a quiet refetch.
            runCatching { load() }
            return null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: ApiError) {
            return (e as? ApiError.Validation)?.let { ChangeOrderLogic.errorMessage(it.errors.errors) } ?: e.userMessage
        } catch (_: Exception) {
            return "Could not propose that change. Please try again."
        } finally { busy = false }
    }

    /// Grafts the new case into the job so its card shows straight away
    /// (the live ping's refetch would get there, but not instantly).
    suspend fun report(kind: String, body: String): Dispute? {
        busy = true
        try {
            val dispute = client.send(CompanyEndpoints.report(jobId, kind, body)).dispute
            job?.let { state = Loadable.Loaded(it.copy(disputes = it.disputes.orEmpty().filter { d -> d.id != dispute.id } + dispute)) }
            return dispute
        } catch (e: Exception) { toast = e.userMessage } finally { busy = false }
        return null
    }

    /// The planned arrival inside the agreed window (org admins); null =
    /// any time. Setting one tells the customer.
    suspend fun setArrival(time: String?) {
        if (busy) return
        busy = true
        try {
            state = Loadable.Loaded(client.send(com.zivett.app.core.models.MyDayEndpoints.setArrival(jobId, time)).job)
            toast = time?.let { "Arrival planned for ${MyDayLogic.formatClock(it)}. The customer is told" } ?: "Arrival back to any time in the window"
        } catch (e: ApiError) { toast = e.first("arrival_time") ?: e.userMessage } catch (e: Exception) { toast = e.userMessage } finally { busy = false }
    }

    /// Takes back the pending ask to move the visit.
    suspend fun withdrawMove() {
        busy = true
        try {
            state = Loadable.Loaded(client.send(CompanyEndpoints.withdrawReschedule(jobId)).job)
            toast = "Move request withdrawn. The visit stays as agreed"
        } catch (e: Exception) { toast = e.userMessage } finally { busy = false }
    }

    suspend fun reportLocation(lat: Double, lng: Double): Boolean {
        try { client.send(CompanyEndpoints.reportLocation(jobId, lat, lng)); return true }
        catch (_: ApiError.Unauthenticated) { return false }
        catch (_: ApiError.Forbidden) { return false }
        catch (_: Exception) { return true } // a rejected glitch point shouldn't stop sharing
    }
}

/// Foreground live-location loop: LocationManager while en route, one
/// POST per 8 s, stops on deny/401/403 — mirrors the web's watchPosition.
class LiveLocationSharer(private val context: Context) {
    var sharing by mutableStateOf(false)
    var notice by mutableStateOf<String?>(null)
    private var lastSent = 0L
    private var send: (suspend (Double, Double) -> Boolean)? = null
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val listener = LocationListener { location -> onLocation(location) }

    val hasPermission: Boolean get() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun start(send: suspend (Double, Double) -> Boolean) {
        this.send = send
        if (!hasPermission) { notice = "Location permission denied. Sharing stopped."; return }
        val provider = if (Build.VERSION.SDK_INT >= 31 && manager.allProviders.contains(LocationManager.FUSED_PROVIDER)) LocationManager.FUSED_PROVIDER else LocationManager.GPS_PROVIDER
        try {
            manager.requestLocationUpdates(provider, 4000L, 5f, listener)
            sharing = true
            notice = null
        } catch (_: SecurityException) {
            notice = "Location permission denied. Sharing stopped."
        }
    }

    fun stop() {
        manager.removeUpdates(listener)
        sharing = false
    }

    private fun onLocation(location: Location) {
        if (!sharing || System.currentTimeMillis() - lastSent < 8000) return
        lastSent = System.currentTimeMillis()
        scope.launch {
            if (send?.invoke(location.latitude, location.longitude) == false) { stop(); notice = "Location sharing stopped." }
        }
    }
}

sealed interface CompanyJobSheet { object ChangeOrder : CompanyJobSheet; object Report : CompanyJobSheet; object Withdraw : CompanyJobSheet; object Assign : CompanyJobSheet; object Start : CompanyJobSheet; object Move : CompanyJobSheet }

@Composable
fun CompanyJobDetailScreen(jobId: Int, openStart: Boolean = false, advanceOnOpen: Boolean = false, onBack: () -> Unit) {
    val environment = LocalAppEnvironment.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = ZTheme.colors
    val model = remember(jobId) { CompanyJobDetailModel(jobId, environment.client) }
    val sharer = remember { LiveLocationSharer(context) }
    var sheet by remember { mutableStateOf<CompanyJobSheet?>(null) }
    val user = environment.session.user
    val myId = user?.id
    val isAdmin = environment.session.user?.organizationRole == OrganizationRole.ADMIN

    // Links can land with the Start job picker open (the web's ?start=1).
    LaunchedEffect(model) {
        model.load()
        if (openStart && model.job?.let { CompanyPresentation.jobAction(it, user) } == CompanyPresentation.JobAction.Start) sheet = CompanyJobSheet.Start
    }
    DisposableEffect(Unit) { onDispose { sharer.stop() } }
    // "Only while using the app": backgrounding the app (Home, lock,
    // another app) stops reporting — the OS only blocks it on Android 10+,
    // and minSdk is 26. Coming back resumes if the job is still en route.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var resumeOnStart = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> if (sharer.sharing) { resumeOnStart = true; sharer.stop() }
                Lifecycle.Event.ON_START -> if (resumeOnStart) {
                    resumeOnStart = false
                    if (model.job?.status == JobStatus.EN_ROUTE && sharer.hasPermission) sharer.start { lat, lng -> model.reportLocation(lat, lng) }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LiveJobEffect(jobId) { model.refresh() }
    // A live refetch can move the job off EnRoute (arrived from another
    // device, cancelled by the booker) — stop broadcasting with it.
    val status = model.job?.status
    LaunchedEffect(status) { if (status != null && status != JobStatus.EN_ROUTE && sharer.sharing) sharer.stop() }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) sharer.start { lat, lng -> model.reportLocation(lat, lng) } else sharer.notice = "Location permission denied. Sharing stopped."
    }
    fun startSharing() {
        if (sharer.hasPermission) sharer.start { lat, lng -> model.reportLocation(lat, lng) } else locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    /// Advance, then sync location sharing to the new status: hitting
    /// EnRoute auto-starts the loop for the person who marked it — only a
    /// tech on the crew can, so it's always the one driving (never a
    /// dispatcher's desk). Leaving EnRoute stops it.
    fun advance() {
        scope.launch {
            model.advance()
            val job = model.job ?: return@launch
            if (job.status == JobStatus.EN_ROUTE && CompanyPresentation.onCrew(job, user) && !sharer.sharing) { startSharing(); model.toast = null }
            else if (job.status != JobStatus.EN_ROUTE && sharer.sharing) sharer.stop()
        }
    }

    // My day's "On my way" lands here and marks it en route once — so the
    // same advance → live-location path runs as the button below.
    var advancedOnOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val loadedJob = model.job
    LaunchedEffect(loadedJob != null) {
        val job = loadedJob ?: return@LaunchedEffect
        if (!advanceOnOpen || advancedOnOpen) return@LaunchedEffect
        advancedOnOpen = true
        if (job.status == JobStatus.ACCEPTED && CompanyPresentation.jobAction(job, user) is CompanyPresentation.JobAction.Advance) advance()
    }

    // Photos AND videos (exported to H.264 MP4 before upload).
    val beforePicker = rememberMediaPicker(8) { picked -> model.uploadEvidence("before", picked.items, picked.notice) }
    val afterPicker = rememberMediaPicker(8) { picked -> model.uploadEvidence("after", picked.items, picked.notice) }

    Column {
        ZTopBar(model.job?.code ?: "Job", onBack = onBack)
        ZToastBox(model.toast ?: sharer.notice, { model.toast = null; sharer.notice = null }) {
            ZScreen(onRefresh = { model.load() }) {
                ZLoadable(model.state, retry = { scope.launch { model.load() } }) { job ->
                    Column(verticalArrangement = Arrangement.spacedBy(ZSpacing.md)) {
                        ZHeroPanel {
                            JobStatusBadge(job.status)
                            Text(job.title, style = ZType.title, color = Color.White)
                            Text(listOfNotNull(job.code, JobPresentation.modeMeta(job.mode).label, job.address, job.unit, job.scheduledDate?.let { JobPresentation.windowSlot(it, job.scheduledWindow) }).joinToString(" · "), style = ZType.caption, color = Color.White.copy(alpha = 0.75f))
                        }
                        // Tap-to-call while the tech is on the road or on site.
                        if (CompanyPresentation.callsUpFront(job)) {
                            ZButton("Call ${job.customerName?.substringBefore(' ')?.ifBlank { null } ?: "customer"}", compact = true, fullWidth = false) {
                                CompanyPresentation.callUri(job.customer?.phone)?.let { openUrl(context, it) }
                            }
                        }

                        // Open support cases lead — they're why the payout is frozen.
                        SupportCaseCards(job, JobPresentation.CaseSide.COMPANY)

                        // Who's on it — the crew the customer is told to expect, lead first.
                        val crewSize = job.crewSize ?: 1
                        val isCrew = crewSize > 1
                        val canAssign = isAdmin && job.status in CompanyPresentation.assignable
                        ZCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ZMono(if (isCrew) "Assigned crew" else "Assigned tech", modifier = Modifier.weight(1f))
                                if (canAssign && job.crewMembers.isNotEmpty()) ZTextAction(if (isCrew) "Change crew" else "Reassign") { sheet = CompanyJobSheet.Assign }
                            }
                            if (isCrew) ZCaption("Your quote was for ${CompanyPresentation.technicians(crewSize)}. The customer sees each name and photo.")
                            job.crewMembers.forEachIndexed { index, tech ->
                                Row(horizontalArrangement = Arrangement.spacedBy(ZSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                    ZPhotoAvatar(tech.photoUrl, tech.name.take(1), 44.dp)
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(ZSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                                            ZBodyStrong(tech.name + if (tech.id == myId) " (you)" else "")
                                            if (isCrew && index == 0) ZBadge("Lead")
                                        }
                                        if (!isCrew) ZCaption("The customer sees this name and photo.")
                                    }
                                }
                            }
                            // Acceptance usually staffs the job — when it couldn't, say so loudly.
                            val missing = job.crewMissing
                            if (missing > 0) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(ZRadius.tile)).background(colors.tone(ZTone.WARNING).let { (_, bg) -> bg }).padding(ZSpacing.md),
                                    verticalArrangement = Arrangement.spacedBy(ZSpacing.xs),
                                ) {
                                    ZBodyStrong(if (job.crewMembers.isEmpty()) "No tech assigned yet" else "$missing more ${if (missing == 1) "technician" else "technicians"} needed")
                                    ZCaption(
                                        if (isCrew) "The quote was for ${CompanyPresentation.technicians(crewSize)}, so this job needs all of them before it can be started."
                                        else "The customer sees the name and photo of who's coming, so this job needs a tech before it can be started.",
                                        tone = ZTextTone.SOFT,
                                    )
                                    if (canAssign) ZButton(if (isCrew) "Assign the crew" else "Assign a tech", compact = true, fullWidth = false) { sheet = CompanyJobSheet.Assign }
                                }
                            }
                            // The planned arrival inside the agreed window: admins pick a
                            // quarter hour (the customer is told); everyone else reads it.
                            if (CompanyPresentation.plansArrival(job)) {
                                ZDivider()
                                if (isAdmin) {
                                    val window = job.scheduledWindow?.let { JobPresentation.windowLabel(it) } ?: ""
                                    ZDropdown(
                                        "Planned arrival", job.arrivalTime ?: "",
                                        listOf("" to "Any time · $window") + CompanyPresentation.arrivalOptions(job.scheduledWindow).map { it to MyDayLogic.formatClock(it) },
                                    ) { value -> if (value != (job.arrivalTime ?: "") && !model.busy) scope.launch { model.setArrival(value.ifEmpty { null }) } }
                                    ZCaption("Inside the window the customer agreed. They're told the time.")
                                } else {
                                    ZMono("Planned arrival")
                                    ZBody(CompanyPresentation.arrivalLabel(job))
                                }
                            }
                        }

                        // Status + actions
                        ZCard {
                            // The primary action (`companyJobAction`): an org admin STARTS a
                            // won job — confirming who's going — and only a tech on the crew
                            // then marks it en route.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ZHeadline("Job status", modifier = Modifier.weight(1f))
                                when (val action = CompanyPresentation.jobAction(job, user)) {
                                    CompanyPresentation.JobAction.Start -> ZButton("Start job", style = ZButtonStyle.SUCCESS, compact = true, loading = model.busy, fullWidth = false) { sheet = CompanyJobSheet.Start }
                                    is CompanyPresentation.JobAction.Advance -> ZButton(action.label, style = ZButtonStyle.SUCCESS, compact = true, loading = model.busy, fullWidth = false) { advance() }
                                    is CompanyPresentation.JobAction.Waiting -> ZCaption(action.label)
                                    null -> Unit
                                }
                            }
                            // The Start job step, said plainly to whoever's looking: an
                            // auto-assigned tech learns the job is theirs and what happens
                            // next; an admin sees who's already lined up.
                            CompanyPresentation.startNotice(job, user)?.let { ZBanner(it, tone = ZTone.INFO) }
                            TimelineStepper(JobPresentation.timeline(job.status))
                        }

                        // The agreed slot and any pending ask to move it.
                        VisitTimeCard(job, isAdmin, model.busy, onMove = { sheet = CompanyJobSheet.Move }, onWithdraw = { scope.launch { model.withdrawMove() } })

                        if (job.status == JobStatus.EN_ROUTE) {
                            ZCard {
                                ZBodyStrong("Live location")
                                ZCaption("Share your position so the customer can watch you arrive. Keep the app open while driving.")
                                ZButton(if (sharer.sharing) "Sharing, tap to stop" else "Share live location", style = if (sharer.sharing) ZButtonStyle.SUCCESS else ZButtonStyle.OUTLINE, compact = true, fullWidth = false) {
                                    if (sharer.sharing) sharer.stop() else startSharing()
                                }
                            }
                        }

                        // The same breadcrumb the booker watches — the dispatcher's view of the crew's progress.
                        if (job.lat != null && job.status in setOf(JobStatus.EN_ROUTE, JobStatus.ARRIVED)) {
                            JobTrackingMap(job, JobArea.companyThread, locationRequest = { id, after -> CompanyEndpoints.location(id, after) }, modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(ZRadius.panel)))
                        }

                        // Directions + customer
                        ZCard {
                            ZMono("Customer")
                            ZBodyStrong(job.customerName ?: "Customer")
                            job.customer?.phone?.let { phone ->
                                CompanyPresentation.callUri(phone)?.let { uri -> ZTextAction(phone) { openUrl(context, uri) } }
                            }
                            ZCaption(listOfNotNull(job.address, job.tenant).joinToString(" · "))
                            Row(horizontalArrangement = Arrangement.spacedBy(ZSpacing.xs)) {
                                if (job.lat != null && job.lng != null) ZButton("Get directions", style = ZButtonStyle.OUTLINE, compact = true, fullWidth = false) { openUrl(context, "https://www.google.com/maps/dir/?api=1&destination=${job.lat},${job.lng}") }
                                ZButton("Report a problem", style = ZButtonStyle.GHOST, compact = true, fullWidth = false) { sheet = CompanyJobSheet.Report }
                            }
                        }

                        ZCard(padding = 0.dp) {
                            ZNavRow("Messages", "Chat with the booker about this job", onClick = { nav.navigate(ConversationRoute(job.id, Areas.COMPANY, job.customerName ?: "Customer", job.title)) }) { ZIconTile(Icons.AutoMirrored.Outlined.Chat) }
                        }

                        // Booker's brief
                        ZCard {
                            ZMono("What the booker told us")
                            job.intakeAnswers?.takeIf { it.isNotEmpty() }?.let { IntakeChips(it) }
                            job.issue?.let { ZBody(it) }
                            val issuePhotos = (job.photos ?: emptyList()).filter { it.kind == "issue" }
                            if (issuePhotos.isNotEmpty()) { ZMono("Photos from the booker"); PhotoGrid(issuePhotos) }
                            job.accessNotes?.takeIf { it.isNotEmpty() }?.let { ZMono("Access notes"); ZBody(it, tone = ZTextTone.SOFT) }
                        }

                        // Every photo and video shared in the thread.
                        FromMessagesSection(job.id, environment.client, JobArea.companyThread, enabled = true, refreshKey = job.status)

                        // Work evidence
                        ZCard {
                            ZHeadline("Work evidence")
                            ZCaption("Before/after photos and videos protect you in disputes and build your passport record.")
                            EvidenceSection("Before", "before", job, model, beforePicker)
                            EvidenceSection("After", "after", job, model, afterPicker)
                        }

                        // Money
                        val invoice = job.invoice
                        val accepted = job.acceptedQuote
                        if (invoice != null) {
                            ZCard {
                                Row(verticalAlignment = Alignment.CenterVertically) { ZMono("Invoice", modifier = Modifier.weight(1f)); val meta = JobPresentation.invoiceStatusMeta(invoice.status); ZBadge(meta.label, meta.tone) }
                                ZMonoLarge(Money.format(invoice.totalCents))
                                invoice.number?.let { ZTextAction(it) { nav.navigate(CompanyInvoiceRoute(invoice.id)) } }
                            }
                        } else if (accepted != null) {
                            ZCard {
                                ZMono("Agreed price")
                                // The quote plus approved changes, as the web's card.
                                ZMonoLarge(Money.format(accepted.amountCents + ChangeOrderLogic.approvedCents(job)))
                                ZCaption(ChangeOrderLogic.agreedDetail(accepted.amountCents, ChangeOrderLogic.approvedCents(job)))
                                // Legacy escape hatch: pre-auto-invoice jobs can sit Completed-but-uninvoiced.
                                if (job.status == JobStatus.COMPLETED) ZButton("Send invoice", compact = true, loading = model.busy, fullWidth = false) { scope.launch { model.sendInvoice() } }
                            }
                        }

                        // Change orders
                        val changeOrdersOpen = job.status in setOf(JobStatus.ACCEPTED, JobStatus.EN_ROUTE, JobStatus.ARRIVED, JobStatus.IN_PROGRESS, JobStatus.COMPLETED) && job.invoice == null
                        val orders = job.changeOrders ?: emptyList()
                        if (orders.isNotEmpty() || changeOrdersOpen) {
                            ZCard {
                                ZHeadline("Change orders")
                                orders.sortedByDescending { it.id }.forEachIndexed { index, order ->
                                    if (index > 0) ZDivider()
                                    ChangeOrderSummary(order, ChangeOrderAudience.COMPANY)
                                }
                                if (changeOrdersOpen) {
                                    ZButton("Propose a change", style = ZButtonStyle.OUTLINE, compact = true, fullWidth = false) { sheet = CompanyJobSheet.ChangeOrder }
                                    ZCaption("Add labour, materials or a fee, or a credit for work taken off. Small changes and credits apply straight away; the rest wait for the booker.")
                                }
                            }
                        }

                        // Danger zone — the one destructive act, kept at the very bottom.
                        if (CompanyPresentation.canWithdraw(job.status, environment.session.user?.organizationRole)) {
                            Column(verticalArrangement = Arrangement.spacedBy(ZSpacing.xs), modifier = Modifier.padding(top = ZSpacing.lg)) {
                                ZDivider()
                                ZCaption("Can't do this job? Withdrawing returns it to the marketplace and affects your reliability record.")
                                ZTextAction("Withdraw from this job", color = colors.danger) { sheet = CompanyJobSheet.Withdraw }
                            }
                        }
                        Spacer(Modifier.padding(ZSpacing.lg))
                    }
                }
            }
        }
    }

    when (sheet) {
        CompanyJobSheet.ChangeOrder -> ChangeOrderSheet(model) { sheet = null }
        CompanyJobSheet.Report -> CompanyReportSheet(model) { sheet = null }
        CompanyJobSheet.Assign, CompanyJobSheet.Start -> model.job?.let { job ->
            val starting = sheet == CompanyJobSheet.Start
            CrewPickerSheet(job, starting, model.roster, loadRoster = { model.loadRoster() }, save = { ids -> if (starting) model.start(ids) else model.assign(ids) }) { sheet = null }
        }
        CompanyJobSheet.Move -> MoveVisitSheet(jobId, model.job?.code, environment.client, onDismiss = { sheet = null }) { job, message ->
            model.state = Loadable.Loaded(job); model.toast = message; sheet = null
        }
        CompanyJobSheet.Withdraw -> model.job?.let { job -> CompanyWithdrawSheet(job, model, onDismiss = { sheet = null }, done = { sheet = null; onBack() }) }
        null -> Unit
    }
}

@Composable
private fun EvidenceSection(title: String, kind: String, job: Job, model: CompanyJobDetailModel, picker: MediaPickerState) {
    val scope = rememberCoroutineScope()
    val photos = (job.photos ?: emptyList()).filter { it.kind == kind }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ZMono(title)
        PhotoGrid(photos, onDelete = { photo -> scope.launch { model.deletePhoto(photo) } })
        if (job.status != JobStatus.CANCELLED && photos.size < 8) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, tint = ZTheme.colors.link)
                ZTextAction(
                    when { picker.preparing -> "Preparing video…"; model.busy -> "Uploading…"; else -> "Add ${title.lowercase()} photos or videos" },
                    enabled = !model.busy && !picker.preparing, onClick = picker.pickLibrary,
                )
            }
        }
    }
}

/// The pro's change form (web `ChangeOrderModal.vue`): what's changing, why,
/// line items built like the quote's (a discount reads "Credit"), and a summary
/// that says what it does to the price and whether it applies now or waits.
@Composable
private fun ChangeOrderSheet(model: CompanyJobDetailModel, onDismiss: () -> Unit) {
    val job = model.job ?: return
    val scope = rememberCoroutineScope()
    val colors = ZTheme.colors
    val rateCents = job.acceptedQuote?.hourlyRateCents
    var label by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(listOf(ChangeOrderLogic.starterLine(rateCents))) }
    var materials by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val totalCents = QuoteLineLogic.total(lines)
    val hasMaterials = ChangeOrderLogic.hasMaterials(lines)
    val atCost = materials && hasMaterials
    val priceNow = ChangeOrderLogic.priceNow(job)
    val appliesNow = ChangeOrderLogic.appliesNow(totalCents, atCost, job.changeOrderAutoLeftCents)
    val problem = ChangeOrderLogic.problem(label, lines, priceNow)

    ZSheet(onDismiss = onDismiss, title = "Propose a change", dismissable = !model.busy) {
        ZTextField("What's changing", label, { if (it.length <= 120) label = it; error = null }, placeholder = "Replace the corroded shut-off valve", capitalization = KeyboardCapitalization.Sentences)
        ZTextArea("Why (optional)", note, { if (it.length <= 1000) note = it; error = null }, placeholder = "Once the wall was open, the valve behind it was seized and leaking.", minLines = 3)
        ZCaption("The booker reads this before they approve. Say what you found.", tone = ZTextTone.FAINT)

        ZHeadline("Line items")
        ZCaption("Add labour hours, materials or a fee, the same way you built your quote. Use a Credit line for work you're taking off the job.")
        lines.forEach { line ->
            androidx.compose.runtime.key(line.id) {
                QuoteLineEditor(
                    line,
                    change = { updated -> lines = lines.map { if (it.id == line.id) updated else it }; error = null },
                    remove = { lines = lines.filterNot { it.id == line.id }; error = null },
                    changeOrder = true,
                    pickKind = { current, kind -> ChangeOrderLogic.withKind(current, kind, rateCents) },
                )
            }
        }
        if (lines.size < 40) ZButton("+ Add line item", style = ZButtonStyle.OUTLINE, compact = true, fullWidth = false) { lines = lines + QuoteLineDraft() }

        if (hasMaterials) {
            ZCheckbox(materials, { materials = it }) {
                Column {
                    ZCaption("Bill the materials at cost, with no commission", tone = ZTextTone.INK)
                    ZCaption("The booker approves every change with materials at cost, whatever its size.")
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(ZRadius.card)).background(colors.surfaceSunken).padding(ZSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row {
                ZBodyStrong(if (totalCents < 0) "Takes off" else "Adds", modifier = Modifier.weight(1f))
                ZBodyStrong(Money.format(kotlin.math.abs(totalCents)), color = if (totalCents < 0) colors.success else null)
            }
            if (priceNow != null) {
                Row {
                    ZCaption("Agreed price", tone = ZTextTone.SOFT, modifier = Modifier.weight(1f))
                    ZCaption("${Money.format(priceNow)} → ${Money.format(priceNow + totalCents)}", tone = ZTextTone.SOFT)
                }
            }
            if (totalCents != 0) ZCaption(ChangeOrderLogic.outcomeLine(totalCents, appliesNow))
        }

        error?.let { ZBanner(it, tone = ZTone.DANGER) }
        ZButton(problem ?: ChangeOrderLogic.buttonLabel(appliesNow), loading = model.busy, enabled = problem == null) {
            scope.launch {
                val failure = model.proposeChangeOrder(
                    ChangeOrderBody(
                        label = label.trim(),
                        note = note.trim().ifEmpty { null },
                        lineItems = QuoteLineLogic.body(lines),
                        materials = atCost,
                    ),
                )
                if (failure == null) onDismiss() else error = failure
            }
        }
        ZTextAction("Cancel", enabled = !model.busy, onClick = onDismiss)
    }
}

@Composable
private fun CompanyReportSheet(model: CompanyJobDetailModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf("conduct") }
    var body by remember { mutableStateOf("") }
    var opened by remember { mutableStateOf<Dispute?>(null) }
    val kinds = listOf("conduct" to "Conduct or behaviour", "quality" to "Job or site issue", "safety" to "Safety concern")
    ZSheet(onDismiss = onDismiss) {
        val done = opened
        if (done != null) {
            ZMono("Case opened")
            ZTitle("${done.code ?: "Case"}: support will follow up")
            ZBody("Our team can see the job and your report. We'll follow up by notification.", tone = ZTextTone.SOFT)
            ZButton("Done", onClick = onDismiss)
        } else {
            ZTitle("Report a problem")
            ZBanner("If anyone is in immediate danger, call 911 first. Safety reports go straight to our team with top priority.", tone = ZTone.DANGER)
            for ((key, label) in kinds) ZChoiceTile(label.take(2).uppercase(), label, "", selected = kind == key, tone = if (key == "safety") ZTone.DANGER else ZTone.WARNING) { kind = key }
            ZTextArea("What happened?", body, { body = it }, placeholder = "Describe what happened, when, and who was involved.")
            ZButton("Send report", style = ZButtonStyle.DANGER, loading = model.busy, enabled = body.isNotBlank()) { scope.launch { opened = model.report(kind, body) } }
        }
    }
}

@Composable
private fun CompanyWithdrawSheet(job: Job, model: CompanyJobDetailModel, onDismiss: () -> Unit, done: () -> Unit) {
    val scope = rememberCoroutineScope()
    ZSheet(onDismiss = onDismiss, title = "Withdraw from ${job.code ?: "this job"}?") {
        ZBody("The job goes back to the marketplace and the booker is notified that you stepped away.", tone = ZTextTone.SOFT)
        ZBanner("ZiVETT records every withdrawal on your reliability record. A second withdrawal within 30 days pauses your opportunities feed for 24 hours. Taking this booker's work off-platform breaches the marketplace terms.", tone = ZTone.WARNING)
        ZButton("Withdraw", style = ZButtonStyle.DANGER, loading = model.busy) { scope.launch { if (model.withdraw()) done() } }
        ZButton("Keep the job", style = ZButtonStyle.OUTLINE, onClick = onDismiss)
    }
}
