package com.zivett.app

import com.zivett.app.core.chat.EmojiCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/// The emoji panel is a verbatim mirror of the web's
/// `resources/js/lib/emoji.js`: same categories in the same order with
/// the same number of entries (counted from that file, 2026-12-08).
class EmojiCatalogTest {
    @Test fun categoriesMatchTheWebSet() {
        assertEquals(
            listOf("smileys" to 80, "people" to 68, "home" to 64, "work" to 48, "nature" to 40, "symbols" to 44),
            EmojiCatalog.categories.map { it.key to it.emoji.size },
        )
        assertEquals(
            listOf("Smileys", "Gestures & people", "Home & tools", "Work & time", "Nature & food", "Symbols"),
            EmojiCatalog.categories.map { it.label },
        )
        assertEquals(listOf("🙂", "👍", "🔧", "📅", "🌤️", "✅"), EmojiCatalog.categories.map { it.icon })
        assertEquals(Entry("😀", "grin smile happy"), EmojiCatalog.categories.first().emoji.first())
        assertEquals(Entry("🟩", "green square"), EmojiCatalog.categories.last().emoji.last())
    }

    @Test fun searchMatchesInsideTheNames() {
        assertEquals(listOf("🔧"), EmojiCatalog.search("wrench"))
        assertTrue("👍" in EmojiCatalog.search("  Thumbs "))
        assertTrue(EmojiCatalog.search("   ").isEmpty())
        // "heart" sits inside "heart eyes love" and every heart colour.
        assertTrue(EmojiCatalog.search("heart").size > 5)
    }

    @Test fun recentKeepsTheNewest24WithoutRepeats() {
        var recent = emptyList<String>()
        for (entry in EmojiCatalog.categories.first().emoji.take(30)) recent = EmojiCatalog.remembering(recent, entry.emoji)
        assertEquals(24, recent.size)
        assertEquals(EmojiCatalog.categories.first().emoji[29].emoji, recent.first())
        recent = EmojiCatalog.remembering(recent, recent.last())
        assertEquals(24, recent.size)
        assertEquals(recent.first(), EmojiCatalog.categories.first().emoji[6].emoji)
    }

    @Test fun jumboIsOneToThreeEmojiAndNothingElse() {
        assertTrue(EmojiCatalog.isJumbo("👍"))
        assertTrue(EmojiCatalog.isJumbo(" 🎉 🎉🎉 "))
        assertTrue(EmojiCatalog.isJumbo("❤️"))
        assertTrue(EmojiCatalog.isJumbo("🧑‍🔧"))
        assertTrue(EmojiCatalog.isJumbo("👍🏽"))
        assertFalse(EmojiCatalog.isJumbo("👍👍👍👍"))
        assertFalse(EmojiCatalog.isJumbo("ok 👍"))
        assertFalse(EmojiCatalog.isJumbo("123"))
        assertFalse(EmojiCatalog.isJumbo(""))
        assertFalse(EmojiCatalog.isJumbo(null))
    }

    private fun Entry(emoji: String, names: String) = EmojiCatalog.Entry(emoji, names)
}
