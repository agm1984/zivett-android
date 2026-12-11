package com.zivett.app.features.customer.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zivett.app.core.chat.EmojiCatalog
import com.zivett.app.core.chat.RecentEmojiStore
import com.zivett.app.design.ZCaption
import com.zivett.app.design.ZLabel
import com.zivett.app.design.ZTheme
import com.zivett.app.design.ZType
import kotlinx.coroutines.launch

/// The chat's emoji panel (docs/mobile-api.md UI kit): a search field,
/// the Recent row (last 24 picks, device-local), category tabs and an
/// 8-column grid over `EmojiCatalog` — the web's set, verbatim. On a
/// phone it takes the keyboard's place; the screen swaps the two.
@Composable
fun EmojiPanel(onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = ZTheme.colors
    val store = remember { RecentEmojiStore(context) }
    var recent by remember { mutableStateOf(store.read()) }
    var query by remember { mutableStateOf("") }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    fun pick(emoji: String) {
        recent = store.remember(emoji)
        onPick(emoji)
    }

    // Section starts in the flat grid: each header is one full-width item.
    val sections: List<Pair<String, List<String>>> = remember(recent) {
        listOfNotNull(recent.takeIf { it.isNotEmpty() }?.let { "Recent" to it }) +
            EmojiCatalog.categories.map { it.label to it.emoji.map { e -> e.emoji } }
    }
    val starts = remember(sections) { sections.runningFold(0) { at, (_, list) -> at + 1 + list.size }.dropLast(1) }
    val current by remember(starts) { derivedStateOf { starts.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceAtLeast(0) } }

    Column(modifier = modifier.fillMaxWidth().height(300.dp).background(colors.surface)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            placeholder = { Text("Search emoji", style = ZType.body, color = colors.inkFaint) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.inkMuted) },
            textStyle = ZType.body.copy(color = colors.ink), shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.navy, unfocusedBorderColor = colors.border, focusedContainerColor = colors.surfaceAlt, unfocusedContainerColor = colors.surfaceAlt),
        )
        if (query.isNotBlank()) {
            val found = EmojiCatalog.search(query)
            if (found.isEmpty()) ZCaption("No emoji match \"${query.trim()}\".", modifier = Modifier.padding(12.dp))
            LazyVerticalGrid(columns = GridCells.Fixed(8), modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                items(found.size) { i -> EmojiCell(found[i]) { pick(found[i]) } }
            }
            return@Column
        }
        // Category tabs: Recent (when there is one) then each category's icon.
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            sections.forEachIndexed { i, (label, _) ->
                val selected = i == current
                Box(
                    modifier = Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (selected) colors.surfaceSunken else colors.surface)
                        .clickable(onClickLabel = label) { scope.launch { grid.scrollToItem(starts[i]) } }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    if (label == "Recent") Icon(Icons.Outlined.Schedule, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(20.dp))
                    else Text(EmojiCatalog.categories.first { it.label == label }.icon, fontSize = 20.sp)
                }
            }
        }
        LazyVerticalGrid(columns = GridCells.Fixed(8), state = grid, modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
            for ((label, list) in sections) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "header-$label") {
                    ZLabel(label, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp))
                }
                items(list.size, key = { "$label-$it" }) { i -> EmojiCell(list[i]) { pick(list[i]) } }
            }
        }
    }
}

@Composable
private fun EmojiCell(emoji: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = 26.sp) }
}
