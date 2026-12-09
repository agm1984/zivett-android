package com.zivett.app.core.chat

import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/// The chat emoji panel's set: a VERBATIM mirror of the web's
/// `resources/js/lib/emoji.js` (`EMOJI_CATEGORIES`) and iOS
/// `Core/Chat/EmojiCatalog.swift`, so a person sees the same panel
/// everywhere. Keep the three identical: same categories, same order,
/// same names. Each entry is an emoji plus its search words. No
/// skin-tone variants: the keyboard covers those.
object EmojiCatalog {
    data class Entry(val emoji: String, val names: String)
    data class Category(val key: String, val label: String, val icon: String, val emoji: List<Entry>)

    /// The panel's own Recent row: the last picks, newest first, device only.
    const val RECENT_LIMIT = 24

    val categories: List<Category> = listOf(
        Category(
            key = "smileys",
            label = "Smileys",
            icon = "🙂",
            emoji = listOf(
                Entry("😀", "grin smile happy"), Entry("😃", "smile happy"), Entry("😄", "smile laugh"), Entry("😁", "grin beam"),
                Entry("😆", "laugh"), Entry("😅", "sweat relief"), Entry("😂", "joy tears laugh"), Entry("🤣", "rofl laugh"),
                Entry("🙂", "slight smile"), Entry("🙃", "upside down"), Entry("😉", "wink"), Entry("😊", "blush smile"),
                Entry("😇", "angel innocent"), Entry("🥰", "love hearts"), Entry("😍", "heart eyes love"), Entry("🤩", "star struck"),
                Entry("😘", "kiss"), Entry("😋", "yum"), Entry("😛", "tongue"), Entry("😜", "wink tongue"),
                Entry("🤪", "zany crazy"), Entry("🤗", "hug"), Entry("🤭", "oops hand mouth"), Entry("🤫", "shush quiet"),
                Entry("🤔", "thinking hmm"), Entry("🤐", "zipper quiet"), Entry("🤨", "raised eyebrow"), Entry("😐", "neutral"),
                Entry("😑", "expressionless"), Entry("😶", "no mouth"), Entry("😏", "smirk"), Entry("😒", "unamused"),
                Entry("🙄", "eye roll"), Entry("😬", "grimace yikes"), Entry("😌", "relieved"), Entry("😔", "pensive"),
                Entry("😪", "sleepy"), Entry("😴", "sleep"), Entry("😷", "mask sick"), Entry("🤒", "sick thermometer"),
                Entry("🤕", "hurt bandage"), Entry("🥵", "hot"), Entry("🥶", "cold freezing"), Entry("😵", "dizzy"),
                Entry("🤯", "mind blown"), Entry("🤠", "cowboy"), Entry("🥳", "party celebrate"), Entry("😎", "cool sunglasses"),
                Entry("🤓", "nerd"), Entry("🧐", "monocle inspect"), Entry("😕", "confused"), Entry("😟", "worried"),
                Entry("🙁", "frown"), Entry("😮", "wow open mouth"), Entry("😲", "astonished"), Entry("😳", "flushed"),
                Entry("🥺", "pleading"), Entry("😦", "frowning"), Entry("😨", "fearful"), Entry("😰", "anxious sweat"),
                Entry("😢", "cry sad"), Entry("😭", "sob"), Entry("😱", "scream"), Entry("😖", "confounded"),
                Entry("😣", "persevere"), Entry("😞", "disappointed"), Entry("😓", "downcast sweat"), Entry("😩", "weary"),
                Entry("😫", "tired"), Entry("🥱", "yawn"), Entry("😤", "huff triumph"), Entry("😡", "angry pout"),
                Entry("😠", "angry"), Entry("🤬", "swear"), Entry("😈", "devil"), Entry("💀", "skull dead"),
                Entry("💩", "poop"), Entry("🤡", "clown"), Entry("👻", "ghost"), Entry("🤖", "robot"),
            ),
        ),
        Category(
            key = "people",
            label = "Gestures & people",
            icon = "👍",
            emoji = listOf(
                Entry("👍", "thumbs up yes ok"), Entry("👎", "thumbs down no"), Entry("👌", "ok"), Entry("✌️", "peace victory"),
                Entry("🤞", "fingers crossed luck"), Entry("🤟", "love you"), Entry("🤘", "rock"), Entry("🤙", "call me"),
                Entry("👈", "point left"), Entry("👉", "point right"), Entry("👆", "point up"), Entry("👇", "point down"),
                Entry("☝️", "one index"), Entry("✋", "hand stop"), Entry("🤚", "raised back hand"), Entry("🖐️", "hand fingers"),
                Entry("👋", "wave hello bye"), Entry("🤝", "handshake deal"), Entry("🙏", "please thanks pray"), Entry("👏", "clap"),
                Entry("🙌", "raise hands hooray"), Entry("👐", "open hands"), Entry("🤲", "palms up"), Entry("✊", "fist"),
                Entry("👊", "punch fist bump"), Entry("💪", "strong muscle"), Entry("✍️", "write"), Entry("🤳", "selfie"),
                Entry("👀", "eyes look"), Entry("👁️", "eye"), Entry("👂", "ear"), Entry("👃", "nose"),
                Entry("🧠", "brain"), Entry("👶", "baby"), Entry("🧒", "child"), Entry("👦", "boy"),
                Entry("👧", "girl"), Entry("🧑", "person"), Entry("👨", "man"), Entry("👩", "woman"),
                Entry("🧓", "older person"), Entry("👴", "old man"), Entry("👵", "old woman"), Entry("👷", "construction worker"),
                Entry("🧑‍🔧", "mechanic tradesperson"), Entry("🧑‍🏭", "factory worker"), Entry("🧑‍💼", "office worker"), Entry("🧑‍🍳", "cook"),
                Entry("🙋", "raise hand"), Entry("🤷", "shrug"), Entry("🤦", "facepalm"), Entry("🙅", "no gesture"),
                Entry("🙆", "ok gesture"), Entry("💁", "info desk"), Entry("🏃", "run"), Entry("🚶", "walk"),
                Entry("👪", "family"), Entry("❤️", "heart love red"), Entry("🧡", "orange heart"), Entry("💛", "yellow heart"),
                Entry("💚", "green heart"), Entry("💙", "blue heart"), Entry("💜", "purple heart"), Entry("🖤", "black heart"),
                Entry("🤍", "white heart"), Entry("💔", "broken heart"), Entry("💕", "two hearts"), Entry("💯", "hundred perfect"),
            ),
        ),
        Category(
            key = "home",
            label = "Home & tools",
            icon = "🔧",
            emoji = listOf(
                Entry("🏠", "house home"), Entry("🏡", "house garden"), Entry("🏘️", "houses"), Entry("🏢", "office building"),
                Entry("🏬", "store building"), Entry("🏚️", "derelict house"), Entry("🚪", "door"), Entry("🪟", "window"),
                Entry("🛏️", "bed"), Entry("🛋️", "couch sofa"), Entry("🪑", "chair"), Entry("🚽", "toilet"),
                Entry("🚿", "shower"), Entry("🛁", "bathtub"), Entry("🪠", "plunger"), Entry("🧻", "paper roll"),
                Entry("🧼", "soap"), Entry("🧽", "sponge"), Entry("🧹", "broom sweep"), Entry("🧺", "basket laundry"),
                Entry("🪣", "bucket"), Entry("🧴", "lotion bottle"), Entry("🔧", "wrench"), Entry("🔨", "hammer"),
                Entry("🪛", "screwdriver"), Entry("🪚", "saw"), Entry("⚒️", "hammer pick"), Entry("🛠️", "tools"),
                Entry("🔩", "nut bolt"), Entry("⚙️", "gear"), Entry("🧰", "toolbox"), Entry("🪜", "ladder"),
                Entry("🧱", "brick"), Entry("🪵", "wood log"), Entry("🔌", "plug electric"), Entry("💡", "light bulb idea"),
                Entry("🔦", "flashlight"), Entry("🕯️", "candle"), Entry("🔋", "battery"), Entry("🪫", "low battery"),
                Entry("🧯", "fire extinguisher"), Entry("🔥", "fire"), Entry("💧", "water drop"), Entry("🌊", "water wave flood"),
                Entry("❄️", "snow cold"), Entry("🌡️", "thermometer temperature"), Entry("🖌️", "paintbrush"), Entry("🎨", "paint palette"),
                Entry("📏", "ruler"), Entry("📐", "triangle ruler"), Entry("✂️", "scissors"), Entry("🔑", "key"),
                Entry("🗝️", "old key"), Entry("🔒", "locked"), Entry("🔓", "unlocked"), Entry("🧲", "magnet"),
                Entry("🪤", "mouse trap"), Entry("🐀", "rat pest"), Entry("🐜", "ant pest"), Entry("🪳", "cockroach pest"),
                Entry("🕷️", "spider"), Entry("🦟", "mosquito"), Entry("🌱", "seedling plant"), Entry("🪴", "potted plant"),
            ),
        ),
        Category(
            key = "work",
            label = "Work & time",
            icon = "📅",
            emoji = listOf(
                Entry("📅", "calendar date"), Entry("🗓️", "calendar spiral"), Entry("⏰", "alarm clock"), Entry("⏱️", "stopwatch"),
                Entry("⌛", "hourglass"), Entry("⏳", "hourglass waiting"), Entry("🕐", "one oclock time"), Entry("🕒", "three oclock"),
                Entry("🕕", "six oclock"), Entry("🕘", "nine oclock"), Entry("📞", "phone call"), Entry("📱", "mobile phone"),
                Entry("💬", "speech chat"), Entry("🗨️", "speech left"), Entry("📧", "email"), Entry("✉️", "envelope"),
                Entry("📝", "memo note"), Entry("📋", "clipboard"), Entry("📄", "document page"), Entry("🧾", "receipt"),
                Entry("💵", "dollar money"), Entry("💰", "money bag"), Entry("💳", "credit card"), Entry("🏦", "bank"),
                Entry("📦", "package box"), Entry("🚚", "truck delivery"), Entry("🛻", "pickup truck"), Entry("🚐", "van"),
                Entry("🚗", "car"), Entry("🅿️", "parking"), Entry("📍", "pin location"), Entry("🗺️", "map"),
                Entry("🧭", "compass"), Entry("📸", "camera flash"), Entry("📷", "camera photo"), Entry("🎥", "movie camera video"),
                Entry("🔍", "search magnify"), Entry("📈", "chart up"), Entry("📉", "chart down"), Entry("📌", "pushpin"),
                Entry("📎", "paperclip"), Entry("🖊️", "pen"), Entry("✏️", "pencil"), Entry("🗑️", "trash bin"),
                Entry("🚧", "construction"), Entry("⚠️", "warning"), Entry("🚨", "siren emergency"), Entry("⛑️", "helmet safety"),
            ),
        ),
        Category(
            key = "nature",
            label = "Nature & food",
            icon = "🌤️",
            emoji = listOf(
                Entry("☀️", "sun sunny"), Entry("🌤️", "sun cloud"), Entry("⛅", "partly cloudy"), Entry("☁️", "cloud"),
                Entry("🌧️", "rain"), Entry("⛈️", "storm thunder"), Entry("🌩️", "lightning"), Entry("🌨️", "snow cloud"),
                Entry("☃️", "snowman"), Entry("🌬️", "wind"), Entry("🌈", "rainbow"), Entry("☔", "umbrella rain"),
                Entry("🌳", "tree"), Entry("🌲", "evergreen"), Entry("🍂", "leaves fall"), Entry("🌸", "blossom"),
                Entry("🌻", "sunflower"), Entry("🌷", "tulip"), Entry("🐶", "dog"), Entry("🐱", "cat"),
                Entry("🐾", "paw prints pet"), Entry("🐦", "bird"), Entry("🐝", "bee"), Entry("🦝", "raccoon"),
                Entry("☕", "coffee"), Entry("🍵", "tea"), Entry("🥤", "drink cup"), Entry("🍺", "beer"),
                Entry("🍕", "pizza"), Entry("🍔", "burger"), Entry("🌮", "taco"), Entry("🥪", "sandwich"),
                Entry("🍩", "donut"), Entry("🍪", "cookie"), Entry("🍰", "cake"), Entry("🎂", "birthday cake"),
                Entry("🍎", "apple"), Entry("🍌", "banana"), Entry("🍇", "grapes"), Entry("🍓", "strawberry"),
            ),
        ),
        Category(
            key = "symbols",
            label = "Symbols",
            icon = "✅",
            emoji = listOf(
                Entry("✅", "check done yes"), Entry("☑️", "checkbox"), Entry("✔️", "check mark"), Entry("❌", "cross no"),
                Entry("❎", "cross box"), Entry("❓", "question"), Entry("❗", "exclamation"), Entry("‼️", "double exclamation"),
                Entry("⁉️", "interrobang"), Entry("⭐", "star"), Entry("🌟", "glowing star"), Entry("✨", "sparkles"),
                Entry("🎉", "party popper celebrate"), Entry("🎊", "confetti"), Entry("🎁", "gift"), Entry("🏆", "trophy"),
                Entry("🥇", "first place gold"), Entry("👑", "crown"), Entry("💎", "gem"), Entry("🔔", "bell"),
                Entry("🔕", "bell off mute"), Entry("📢", "loudspeaker"), Entry("🆗", "ok button"), Entry("🆕", "new"),
                Entry("🆘", "sos help"), Entry("⛔", "no entry"), Entry("🚫", "prohibited"), Entry("♻️", "recycle"),
                Entry("➡️", "right arrow"), Entry("⬅️", "left arrow"), Entry("⬆️", "up arrow"), Entry("⬇️", "down arrow"),
                Entry("🔄", "repeat refresh"), Entry("🔁", "repeat"), Entry("➕", "plus"), Entry("➖", "minus"),
                Entry("💲", "dollar sign"), Entry("🔴", "red circle"), Entry("🟢", "green circle"), Entry("🟡", "yellow circle"),
                Entry("🔵", "blue circle"), Entry("⚫", "black circle"), Entry("🟥", "red square"), Entry("🟩", "green square"),
            ),
        ),
    )

    /// Newest first, deduped, capped (web `rememberEmoji`).
    fun remembering(recent: List<String>, emoji: String): List<String> =
        (listOf(emoji) + recent.filter { it != emoji }).take(RECENT_LIMIT)

    /// Every emoji whose search words CONTAIN the query (a substring
    /// match on the whole names string, like the web's `includes`).
    fun search(query: String): List<String> {
        val words = query.trim().lowercase()
        if (words.isEmpty()) return emptyList()
        return categories.flatMap { it.emoji }.filter { it.names.contains(words) }.map { it.emoji }
    }

    /// 1 to 3 emoji and nothing else: the thread draws it large without
    /// a bubble (web `isJumboEmoji`). A cluster counts when it holds an
    /// Extended_Pictographic code point, as the web's regex tests.
    fun isJumbo(text: String?): Boolean {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > 32) return false
        val clusters = graphemes(trimmed.filterNot { it.isWhitespace() })
        return clusters.size in 1..3 && clusters.all { cluster -> cluster.codePoints().anyMatch { isPictographic(it) } }
    }

    /// Grapheme clusters, enough for emoji: a base code point keeps its
    /// variation selectors, skin tones, keycap mark, tag characters and
    /// anything joined by a ZWJ; two regional indicators make a flag.
    /// (`java.text.BreakIterator` on JDK 17 splits ZWJ sequences, so the
    /// JVM unit tests couldn't trust it.)
    fun graphemes(text: String): List<String> {
        val points = text.codePoints().toArray()
        val clusters = mutableListOf<String>()
        var i = 0
        while (i < points.size) {
            val start = i
            val regional = isRegionalIndicator(points[i])
            i++
            if (regional && i < points.size && isRegionalIndicator(points[i])) i++
            while (i < points.size) {
                val cp = points[i]
                when {
                    isExtender(cp) -> i++
                    cp == ZWJ -> { i++; if (i < points.size) i++ }
                    else -> break
                }
            }
            clusters += String(points, start, i - start)
        }
        return clusters
    }

    private const val ZWJ = 0x200D

    private fun isRegionalIndicator(cp: Int) = cp in 0x1F1E6..0x1F1FF

    private fun isExtender(cp: Int) =
        cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F ||
            Character.getType(cp) == Character.NON_SPACING_MARK.toInt() || Character.getType(cp) == Character.ENCLOSING_MARK.toInt()

    /// Unicode's Extended_Pictographic, by range (no JVM property for it).
    fun isPictographic(cp: Int): Boolean = when (cp) {
        0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139, 0x2328, 0x2388, 0x23CF, 0x24C2, 0x25B6, 0x25C0,
        0x2934, 0x2935, 0x2B50, 0x2B55, 0x3030, 0x303D, 0x3297, 0x3299,
        -> true
        in 0x2194..0x2199, in 0x21A9..0x21AA, in 0x231A..0x231B, in 0x23E9..0x23F3, in 0x23F8..0x23FA,
        in 0x25AA..0x25AB, in 0x25FB..0x25FE, in 0x2600..0x27BF, in 0x2B05..0x2B07, in 0x2B1B..0x2B1C,
        -> true
        in 0x1F1E6..0x1F1FF, in 0x1F3FB..0x1F3FF -> false
        in 0x1F000..0x1FFFD -> true
        else -> false
    }
}

/// The Recent row, kept on the device (`zivett.recentEmoji`, a JSON list).
class RecentEmojiStore(context: Context) {
    private val prefs = context.getSharedPreferences("zivett.chat", Context.MODE_PRIVATE)
    private val coder = ListSerializer(String.serializer())

    fun read(): List<String> = runCatching {
        Json.decodeFromString(coder, prefs.getString(KEY, null) ?: "[]").take(EmojiCatalog.RECENT_LIMIT)
    }.getOrDefault(emptyList())

    fun remember(emoji: String): List<String> {
        val next = EmojiCatalog.remembering(read(), emoji)
        prefs.edit().putString(KEY, Json.encodeToString(coder, next)).apply()
        return next
    }

    private companion object { const val KEY = "zivett.recentEmoji" }
}
