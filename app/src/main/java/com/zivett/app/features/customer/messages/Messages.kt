package com.zivett.app.features.customer.messages

import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.sp
import com.zivett.app.core.media.MediaItem
import com.zivett.app.core.media.MediaLayout
import com.zivett.app.core.media.mediaItem
import com.zivett.app.design.MediaTile
import com.zivett.app.design.MediaViewer
import com.zivett.app.design.ZSpinner
import com.zivett.app.features.shared.MediaSourceMenu
import com.zivett.app.features.shared.ThreadMedia
import com.zivett.app.features.shared.rememberMediaPicker
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.unit.dp
import com.zivett.app.app.Areas
import com.zivett.app.app.ConversationRoute
import com.zivett.app.app.JobDetailRoute
import com.zivett.app.app.LocalAppEnvironment
import com.zivett.app.core.Loadable
import com.zivett.app.core.models.BusinessEndpoints
import com.zivett.app.core.models.ConversationParticipant
import com.zivett.app.core.models.ConversationSummary
import com.zivett.app.core.models.CustomerEndpoints
import com.zivett.app.core.models.JobArea
import com.zivett.app.core.models.Message
import com.zivett.app.core.models.MessageSend
import com.zivett.app.core.media.MediaImport
import com.zivett.app.core.media.PreparedMedia
import com.zivett.app.core.models.initialsOf
import com.zivett.app.core.network.ApiClient
import com.zivett.app.core.network.ApiError
import com.zivett.app.core.network.userMessage
import com.zivett.app.core.realtime.RealtimeEvents
import com.zivett.app.core.reloaded
import com.zivett.app.design.ZAvatar
import com.zivett.app.design.ZAvatarShape
import com.zivett.app.design.ZCaption
import com.zivett.app.design.ZCard
import com.zivett.app.design.ZEmptyState
import com.zivett.app.design.ZLoadable
import com.zivett.app.design.ZMono
import com.zivett.app.design.ZScreen
import com.zivett.app.design.ZSpacing
import com.zivett.app.design.ZTextAction
import com.zivett.app.design.ZTextTone
import com.zivett.app.design.ZTheme
import com.zivett.app.design.ZToastBox
import com.zivett.app.design.ZTone
import com.zivett.app.design.ZTopBar
import com.zivett.app.design.ZType
import com.zivett.app.features.company.Dates
import com.zivett.app.features.customer.jobs.JobDetailModel
import com.zivett.app.features.customer.jobs.ReportProblemSheet
import com.zivett.app.features.shared.LocalNav
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/// Inbox grouping for the business inbox: threads grouped by property in
/// the API's order (newest first), so properties order by their newest
/// thread; a request with no property lands under "Other requests".
object MessagesInbox {
    const val otherRequests = "Other requests"

    fun groupByProperty(threads: List<ConversationSummary>): List<Pair<String, List<ConversationSummary>>> =
        threads.groupBy { it.property ?: otherRequests }.toList()
}

/// Inbox: one thread per job. `area` BUSINESS is the property manager's
/// org-wide inbox (web `pages/business/Messages.vue`), grouped by property
/// and pushed from Requests (so it has a back button).
@Composable
fun MessagesScreen(area: String = Areas.CUSTOMER, onBack: (() -> Unit)? = null) {
    val environment = LocalAppEnvironment.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val colors = ZTheme.colors
    var state by remember { mutableStateOf<Loadable<List<ConversationSummary>>>(Loadable.Loading) }
    // Active vs Past (web's tabs): a thread goes read-only once its job
    // settles — history stays readable, out of the way.
    var showingPast by remember { mutableStateOf(false) }

    val business = area == Areas.BUSINESS
    suspend fun load() {
        state = state.reloaded { environment.client.send(if (business) BusinessEndpoints.conversations() else CustomerEndpoints.conversations()).conversations }
    }
    LaunchedEffect(Unit) { load() }

    Column {
        ZTopBar("Messages", onBack = onBack)
        ZScreen(onRefresh = { load() }) {
            ZLoadable(state, retry = { scope.launch { load() } }) { threads ->
                val active = threads.filter { !it.readOnly }
                val past = threads.filter { it.readOnly }
                val shown = if (showingPast) past else active
                Column(verticalArrangement = Arrangement.spacedBy(ZSpacing.xs)) {
                    if (past.isNotEmpty()) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(selected = !showingPast, onClick = { showingPast = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Active (${active.size})") }
                            SegmentedButton(selected = showingPast, onClick = { showingPast = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Past (${past.size})") }
                        }
                    }
                    if (shown.isEmpty()) {
                        if (showingPast) ZEmptyState(Icons.AutoMirrored.Outlined.Chat, "No past conversations", "Threads move here once their job settles.")
                        else if (business) ZEmptyState(Icons.AutoMirrored.Outlined.Chat, "No active conversations", "Threads live here while a request is under way. Messaging opens once a pro is assigned.")
                        else ZEmptyState(Icons.AutoMirrored.Outlined.Chat, "No messages yet", "Once a pro takes your job, you can message them here.")
                    }
                    for ((property, group) in if (business) MessagesInbox.groupByProperty(shown) else listOf("" to shown)) {
                        if (business) ZMono(property, modifier = Modifier.padding(top = ZSpacing.xs))
                        for (thread in group) {
                            ZCard(padding = ZSpacing.sm, onClick = {
                                nav.navigate(ConversationRoute(thread.job.id, area, thread.company ?: thread.job.title, if (business) listOfNotNull(thread.job.code, thread.job.title).joinToString(" · ") else thread.job.title, thread.readOnly, showJobLink = true))
                            }) {
                                Row(horizontalArrangement = Arrangement.spacedBy(ZSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                    ZAvatar(initialsOf(thread.company ?: "?"), ZAvatarShape.COMPANY, 44.dp)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(thread.company ?: thread.job.title, style = if (thread.unreadCount > 0) ZType.bodyStrong else ZType.body, color = colors.ink, maxLines = 1, modifier = Modifier.weight(1f))
                                            thread.lastMessageAt?.let { ZCaption(Dates.relative(it), tone = ZTextTone.FAINT) }
                                        }
                                        ZCaption(thread.lastMessage ?: thread.job.title, maxLines = 1)
                                    }
                                    if (thread.unreadCount > 0) {
                                        Text(thread.unreadCount.toString(), style = ZType.label, color = colors.navyDeep, modifier = Modifier.clip(CircleShape).background(colors.brandGold).padding(horizontal = 7.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.padding(ZSpacing.lg))
                }
            }
        }
    }
}

class ConversationModel(val jobId: Int, private val client: ApiClient, val area: JobArea = JobArea.customer) {
    var state by mutableStateOf<Loadable<List<Message>>>(Loadable.Loading)
    var draft by mutableStateOf("")
    var sending by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    /// The other side of the thread — who can be blocked, who already is.
    var participants by mutableStateOf<List<ConversationParticipant>>(emptyList())
        private set
    /// The realtime channel key (`conversation.{id}`) — known after the
    /// first load; threads are keyed by conversation id, not job id.
    var conversationId by mutableStateOf<Int?>(null)
        private set
    /// For deciding `mine` on pushed messages.
    var currentUserId: Int? = null

    suspend fun load() {
        state = state.reloaded {
            val conversation = client.send(area.conversation(jobId)).conversation
            conversationId = conversation.id
            participants = conversation.participants
            conversation.messages
        }
    }

    val blockable: List<ConversationParticipant> get() = participants.filter { !it.blocked }
    val blocked: List<ConversationParticipant> get() = participants.filter { it.blocked }

    /// Whether a live `message.sent` ping should refetch the thread. The
    /// ping carries no body (`{ id, conversation_id, sender_id }`): our
    /// own sends echo back (the app sends no socket-id for exclusion),
    /// the socket is not filtered for blocked senders, and the poll may
    /// already have the message, so all three are skipped.
    fun wantsRefetch(event: String, payload: String): Boolean {
        if (event != RealtimeEvents.messageSent) return false
        val ping = RealtimeEvents.messagePing(payload) ?: return false
        if (ping.senderId != null && ping.senderId == currentUserId) return false
        if (blocked.any { it.id == ping.senderId }) return false
        return state.value?.none { it.id == ping.id } ?: true
    }

    private var pendingRefetch: kotlinx.coroutines.Job? = null

    /// A live ping: refetch the thread (the same GET the screen loads
    /// with, so the server re-checks access and marks it read) and
    /// replace the messages. A burst of pings folds into one fetch.
    fun receive(event: String, payload: String, scope: CoroutineScope, debounceMillis: Long = 400) {
        if (!wantsRefetch(event, payload)) return
        pendingRefetch?.cancel()
        pendingRefetch = scope.launch {
            delay(debounceMillis)
            load()
        }
    }

    /// Photos and videos waiting in the strip above the field (exported
    /// already, so Send only uploads). Six per message.
    var pending by mutableStateOf<List<PreparedMedia>>(emptyList())
        private set

    /// Picked files join the strip up to the cap; the import's refusal
    /// ("Videos can be up to 3 minutes.") or the cap shows as the error.
    fun attach(picked: List<PreparedMedia>, notice: String? = null) {
        val room = MessageSend.MAX_FILES - pending.size
        pending = pending + picked.take(room.coerceAtLeast(0))
        MediaImport.discard(picked.drop(room.coerceAtLeast(0)))
        error = when {
            picked.size > room -> "Send up to ${MessageSend.MAX_FILES} photos or videos at a time."
            else -> notice ?: error
        }
    }

    fun detach(item: PreparedMedia) {
        pending = pending.filter { it !== item }
        MediaImport.discard(listOf(item))
    }

    val canSend: Boolean get() = !sending && (draft.isNotBlank() || pending.isNotEmpty())

    suspend fun send() {
        if (!canSend) return
        val body = draft.trim()
        val files = pending
        sending = true
        error = null
        try {
            val message = client.send(area.sendMessage(jobId, body, files)).message
            state = Loadable.Loaded((state.value ?: emptyList()) + message)
            draft = ""
            pending = emptyList()
            MediaImport.discard(files)
        } catch (e: CancellationException) {
            throw e
        } catch (apiError: ApiError) {
            error = apiError.first("body") ?: apiError.firstUnder("attachments") ?: apiError.userMessage
        } catch (e: Exception) {
            error = e.userMessage
        } finally {
            sending = false
        }
    }

    /// Block someone on the other side: their messages disappear from
    /// this thread (and every other read) until unblocked. The thread
    /// reloads so the server's filtered view is what's shown.
    suspend fun block(participant: ConversationParticipant) {
        sending = true
        error = null
        try {
            participants = client.send(area.blockUser(jobId, participant.id)).participants
            load()
        } catch (apiError: ApiError) {
            error = apiError.first("user_id") ?: apiError.userMessage
        } catch (e: Exception) {
            error = e.userMessage
        } finally {
            sending = false
        }
    }

    suspend fun unblock(participant: ConversationParticipant) {
        sending = true
        error = null
        try {
            participants = client.send(area.unblockUser(jobId, participant.id)).participants
            load()
        } catch (apiError: ApiError) {
            error = apiError.userMessage
        } catch (e: Exception) {
            error = e.userMessage
        } finally {
            sending = false
        }
    }
}

/// One thread. Live over the conversation's private channel (same
/// Reverb feed as the web); the 15s poll runs only while the socket is
/// down. The overflow menu carries the store-policy pair: block
/// (private, hides the person) and report a problem (reaches support).
@Composable
fun ConversationScreen(jobId: Int, title: String, subtitle: String?, readOnly: Boolean, area: JobArea, showJobLink: Boolean, onBack: () -> Unit) {
    val environment = LocalAppEnvironment.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val colors = ZTheme.colors
    val model = remember(jobId) { ConversationModel(jobId, environment.client, area).also { it.currentUserId = environment.session.user?.id } }
    val listState = rememberLazyListState()
    var menu by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf<ConversationParticipant?>(null) }
    var reporting by remember { mutableStateOf(false) }
    // Reading the thread clears its unread badge server-side; re-read the
    // tab counts on the way out so the dot follows.
    val navBadges = com.zivett.app.features.shared.LocalNavBadges.current
    androidx.compose.runtime.DisposableEffect(navBadges) { onDispose { navBadges?.refreshSoon() } }

    LaunchedEffect(model) {
        model.load()
        while (true) {
            delay(15_000)
            if (!environment.realtime.connected) model.load()
        }
    }
    // Attachment links expire after 6 hours: coming back to the app
    // re-reads the thread so every URL on screen is fresh.
    var resumed by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(model) {
        if (resumed) scope.launch { model.load() }
        resumed = true
        onPauseOrDispose { }
    }
    val conversationId = model.conversationId
    DisposableEffect(conversationId) {
        val live = conversationId?.let { id -> environment.realtime.subscribe("conversation.$id") { event, payload -> model.receive(event, payload, scope) } }
        onDispose { live?.cancel() }
    }
    val count = model.state.value?.size ?: 0
    LaunchedEffect(count) { if (count > 0) listState.animateScrollToItem(count - 1) }

    Column(modifier = Modifier.fillMaxSize().background(colors.cream)) {
        ZTopBar(title, onBack = onBack, subtitle = subtitle, actions = {
            if (showJobLink) ZTextAction("View job") { nav.navigate(JobDetailRoute(jobId, if (area.kind == JobArea.Kind.BUSINESS) Areas.BUSINESS else Areas.CUSTOMER)) }
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Conversation options", tint = colors.inkMuted) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                for (participant in model.blockable) {
                    DropdownMenuItem(text = { Text("Block ${participant.name}", color = colors.danger) }, onClick = { menu = false; blocking = participant })
                }
                for (participant in model.blocked) {
                    DropdownMenuItem(text = { Text("Unblock ${participant.name}") }, onClick = { menu = false; scope.launch { model.unblock(participant) } })
                }
                DropdownMenuItem(text = { Text("Report a problem") }, onClick = { menu = false; reporting = true })
            }
        })
        ZToastBox(model.error, { model.error = null }, modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    when (val state = model.state) {
                        is Loadable.Loaded -> LazyColumn(state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(ZSpacing.md), verticalArrangement = Arrangement.spacedBy(ZSpacing.xs), modifier = Modifier.fillMaxSize()) {
                            if (state.loaded.isEmpty()) item { ZEmptyState(Icons.AutoMirrored.Outlined.Chat, "Say hello", "Messages stay attached to this job.") }
                            itemsIndexed(state.loaded, key = { _, message -> message.id }) { index, message -> MessageBubble(message, Message.senderLine(state.loaded, index)) }
                        }
                        else -> Column(modifier = Modifier.padding(ZSpacing.md)) { ZLoadable(state, retry = { scope.launch { model.load() } }) {} }
                    }
                }
                for (participant in model.blocked) {
                    Row(
                        modifier = Modifier.fillMaxWidth().background(colors.tone(ZTone.NEUTRAL).second).padding(horizontal = ZSpacing.md, vertical = ZSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ZSpacing.sm),
                    ) {
                        ZCaption("You blocked ${participant.name}. Their messages are hidden and they can't message you.", modifier = Modifier.weight(1f))
                        ZTextAction("Unblock") { scope.launch { model.unblock(participant) } }
                    }
                }
                if (readOnly) {
                    ZCaption("This conversation is closed.", modifier = Modifier.padding(ZSpacing.md))
                } else {
                    Composer(model)
                }
            }
        }
    }

    blocking?.let { participant ->
        AlertDialog(
            onDismissRequest = { blocking = null },
            title = { Text("Block ${participant.name}?") },
            text = { Text("You won't see their messages and they won't be able to message you. You can unblock them here any time. To reach our support team, use Report a problem.") },
            confirmButton = { TextButton(onClick = { blocking = null; scope.launch { model.block(participant) } }) { Text("Block", color = colors.danger) } },
            dismissButton = { TextButton(onClick = { blocking = null }) { Text("Cancel") } },
        )
    }
    if (reporting) {
        val detail = remember(jobId) { JobDetailModel(jobId, environment.client, area) }
        ReportProblemSheet(detail, onDismiss = { reporting = false })
    }
}

/// The composer row (docs/mobile-api.md UI kit): attach (paperclip),
/// emoji (smiley), the field, Send; picked files in a strip above it as
/// 64dp tiles with a ×. On a phone the emoji panel takes the keyboard's
/// place; tapping the field brings the keyboard back.
@Composable
private fun Composer(model: ConversationModel) {
    val colors = ZTheme.colors
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var field by remember { mutableStateOf(TextFieldValue(model.draft)) }
    var emoji by remember { mutableStateOf(false) }
    var attachMenu by remember { mutableStateOf(false) }
    val picker = rememberMediaPicker(MessageSend.MAX_FILES) { picked -> model.attach(picked.items, picked.notice) }
    // A send clears the model's draft: follow it.
    LaunchedEffect(model.draft) { if (field.text != model.draft) field = TextFieldValue(model.draft) }
    BackHandler(enabled = emoji) { emoji = false }
    val fieldTaps = remember { MutableInteractionSource() }
    LaunchedEffect(fieldTaps) {
        fieldTaps.interactions.collect { if (it is PressInteraction.Release && emoji) { emoji = false; keyboard?.show() } }
    }

    fun insert(text: String) {
        val start = minOf(field.selection.start, field.selection.end)
        val end = maxOf(field.selection.start, field.selection.end)
        val next = field.text.replaceRange(start, end, text)
        field = TextFieldValue(next, TextRange(start + text.length))
        model.draft = next
    }

    Column(modifier = Modifier.fillMaxWidth().background(colors.surface.copy(alpha = 0.95f)).then(if (emoji) Modifier.navigationBarsPadding() else Modifier.imePadding())) {
        if (model.pending.isNotEmpty() || picker.preparing) {
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = ZSpacing.sm, end = ZSpacing.sm, top = ZSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(ZSpacing.xs),
            ) {
                items(model.pending.size) { i ->
                    val item = model.pending[i]
                    PendingTile(item, onRemove = { model.detach(item) })
                }
                if (picker.preparing) item {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(colors.surfaceSunken), contentAlignment = Alignment.Center) { ZSpinner(size = 20.dp) }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(ZSpacing.sm),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box {
                IconButton(onClick = { attachMenu = true }, enabled = !model.sending && model.pending.size < MessageSend.MAX_FILES) {
                    Icon(Icons.Filled.AttachFile, contentDescription = "Add a photo or video", tint = colors.inkMuted)
                }
                MediaSourceMenu(attachMenu, { attachMenu = false }, picker)
            }
            IconButton(onClick = {
                if (emoji) { emoji = false; focus.requestFocus(); keyboard?.show() } else { keyboard?.hide(); emoji = true }
            }) {
                Icon(if (emoji) Icons.Filled.Keyboard else Icons.Outlined.EmojiEmotions, contentDescription = if (emoji) "Show keyboard" else "Emoji", tint = if (emoji) colors.navy else colors.inkMuted)
            }
            OutlinedTextField(
                value = field, onValueChange = { field = it; model.draft = it.text },
                modifier = Modifier.weight(1f).focusRequester(focus), maxLines = 5, interactionSource = fieldTaps,
                placeholder = { Text("Message", style = ZType.body, color = colors.inkFaint) },
                textStyle = ZType.body.copy(color = colors.ink), shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.navy, unfocusedBorderColor = colors.borderStrong, focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface),
            )
            IconButton(
                onClick = { scope.launch { model.send() } }, enabled = model.canSend && !picker.preparing,
                modifier = Modifier.padding(start = 4.dp).size(44.dp).clip(CircleShape).background(if (model.canSend && !picker.preparing) colors.navy else colors.inkFaint),
            ) {
                if (model.sending) ZSpinner(size = 18.dp, color = colors.onBrand)
                else Icon(Icons.Filled.ArrowUpward, contentDescription = "Send", tint = colors.onBrand)
            }
        }
        if (emoji) EmojiPanel(onPick = { insert(it) })
    }
}

/// A picked file in the strip: 64dp, rounded 10, × to drop it; a video
/// shows its poster, a small play mark and its length.
@Composable
private fun PendingTile(item: PreparedMedia, onRemove: () -> Unit) {
    val preview = when (item) {
        is PreparedMedia.Photo -> MediaItem("pending-${System.identityHashCode(item)}", "", null)
        is PreparedMedia.Video -> MediaItem("pending-${System.identityHashCode(item)}", "", null, isVideo = true, durationSeconds = item.durationSeconds)
    }
    val bytes = when (item) { is PreparedMedia.Photo -> item.jpeg; is PreparedMedia.Video -> item.poster }
    MediaTile(
        preview, size = 64.dp, radius = 10.dp, image = bytes,
        onRemove = onRemove, removeLabel = if (item.isVideo) "Remove video" else "Remove photo",
    )
}

@Composable
fun MessageBubble(message: Message, senderLine: String? = null) {
    val colors = ZTheme.colors
    var viewing by remember { mutableStateOf<Int?>(null) }
    val media = remember(message.attachments) { message.attachments.map { it.mediaItem(ThreadMedia.caption(message)) } }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start) {
        Column(horizontalAlignment = if (message.mine) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.widthIn(max = 300.dp)) {
            // Who's talking, once per run of their messages.
            senderLine?.let { ZCaption(it, tone = ZTextTone.FAINT, maxLines = 1) }
            if (message.isJumboEmoji) {
                // 1 to 3 emoji alone: large, no bubble.
                Text(message.body.trim(), fontSize = 34.sp, lineHeight = 42.sp)
            } else {
                val shape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (message.mine) colors.navy else colors.surface)
                        .then(if (!message.mine) Modifier.border(1.dp, colors.border, shape) else Modifier)
                        .padding(if (media.isEmpty()) 0.dp else 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (media.isNotEmpty()) BubbleMedia(media) { viewing = it }
                    if (message.body.isNotBlank()) {
                        Text(
                            message.body, style = ZType.body, color = if (message.mine) Color.White else colors.ink,
                            modifier = Modifier.padding(horizontal = if (media.isEmpty()) 14.dp else 10.dp, vertical = if (media.isEmpty()) 10.dp else 6.dp),
                        )
                    }
                }
            }
            message.createdAt?.let { ZCaption(Dates.time(it), tone = ZTextTone.FAINT) }
        }
    }
    viewing?.let { start -> MediaViewer(media, start) { viewing = null } }
}

/// Media above the words: one item up to 240dp wide keeping its shape
/// (clamped 3:4 to 16:9, unknown 4:3); two or more as a 2-column grid of
/// square 120dp tiles, rounded 14.
@Composable
private fun BubbleMedia(items: List<MediaItem>, open: (Int) -> Unit) {
    if (items.size == 1) {
        val item = items.first()
        MediaTile(
            item, size = null, radius = 14.dp, onClick = { open(0) },
            modifier = Modifier.width(MediaLayout.SINGLE_MAX_WIDTH.dp).aspectRatio(MediaLayout.aspect(item.width, item.height)),
            image = if (item.isVideo) item.thumbUrl else item.url,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pair.forEachIndexed { col, item -> MediaTile(item, size = MediaLayout.GRID_TILE.dp, radius = 14.dp, onClick = { open(row * 2 + col) }) }
            }
        }
    }
}

@Suppress("unused")
private val keepWidth: Modifier = Modifier.width(0.dp)
