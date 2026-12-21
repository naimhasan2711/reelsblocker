package com.nakibul.hassan.reelsblocker.blocker.engine.detect

import com.nakibul.hassan.reelsblocker.blocker.engine.screen.NodeLabel
import com.nakibul.hassan.reelsblocker.core.testing.FakeScreenQuery
import com.nakibul.hassan.reelsblocker.core.testing.fixtures.Fixture
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChannelMatcherTest {
    private val matcher = ChannelMatcher()
    private val youtube = "com.google.android.youtube"

    private fun matches(
        fixture: Fixture,
        vararg channels: String
    ) = matcher.matches(fixture.packageName, fixture.screen(), channels.toList())

    @Test
    fun `a video page matches its owner's name, ignoring case`() {
        assertTrue(matches(Fixture.YouTubeWatchChannel, "Fixture Channel"))
        assertTrue(matches(Fixture.YouTubeWatchChannel, "other", "fixture channel"))
    }

    @Test
    fun `a channel page matches its title`() {
        assertTrue(matches(Fixture.YouTubeChannelPage, "Fixture Channel"))
    }

    @Test
    fun `other channels, part of a name and an empty list never match`() {
        assertFalse(matches(Fixture.YouTubeWatchChannel, "Another Channel"))
        assertFalse(matches(Fixture.YouTubeWatchChannel, "Fixture"))
        assertFalse(matches(Fixture.YouTubeChannelPage, "Fixture"))
        assertFalse(matches(Fixture.YouTubeWatchChannel))
    }

    @Test
    fun `feeds, Shorts and older screens without the name don't match`() {
        assertFalse(matches(Fixture.YouTubeHomeWithMiniplayer, "Fixture Channel"))
        assertFalse(matches(Fixture.YouTubeShortsTab1, "Fixture Channel"))
        assertFalse(matches(Fixture.YouTubeWatch, "Fixture Channel"))
    }

    @Test
    fun `a recommended video from the channel doesn't close the video above it`() {
        val watch =
            FakeScreenQuery(
                viewIds = setOf("$youtube:id/video_metadata_layout", "$youtube:id/watch_list"),
                labels = listOf(
                    NodeLabel("", "Some other creator 1.2M subscribers"),
                    NodeLabel("", "Blocked Name talks - 12 minutes - Blocked Name, Verified - 3M views")
                )
            )
        assertFalse(matcher.matches(youtube, watch, listOf("Blocked Name")))
        watch.labels = watch.labels + NodeLabel("", "Blocked Name 3.4K subscribers")
        assertTrue(matcher.matches(youtube, watch, listOf("Other", "blocked name")))
    }

    @Test
    fun `the home feed's chips aren't a channel page for a card's name`() {
        val home =
            FakeScreenQuery(
                viewIds = setOf("$youtube:id/tabs_bar_text_tab_view"),
                labels = listOf(NodeLabel("", "A video - 3 minutes - Blocked Name - 10 views"))
            )
        assertFalse(matcher.matches(youtube, home, listOf("Blocked Name")))
    }

    @Test
    fun `a dashed channel name matches its first part or in full`() {
        // Captured on the vivo, 2026-12-21: CoComelon's video page and channel page.
        val watch =
            FakeScreenQuery(
                viewIds = setOf("$youtube:id/video_metadata_layout", "$youtube:id/watch_list"),
                labels = listOf(
                    NodeLabel("", "Cocomelon - Nursery Rhymes, Official Artist Channel 204M subscribers"),
                    NodeLabel("", "Subscribe to Cocomelon - Nursery Rhymes.")
                )
            )
        assertTrue(matcher.matches(youtube, watch, listOf("CoComelon")))
        assertTrue(matcher.matches(youtube, watch, listOf("cocomelon - nursery rhymes")))
        assertFalse(matcher.matches(youtube, watch, listOf("Coco")))
        val page =
            FakeScreenQuery(
                viewIds = setOf("$youtube:id/tabs_bar_text_tab_view"),
                labels = listOf(
                    NodeLabel("Cocomelon - Nursery Rhymes", ""),
                    NodeLabel("", "Cocomelon - Nursery Rhymes, Official Artist Channel")
                )
            )
        assertTrue(matcher.matches(youtube, page, listOf("CoComelon")))
        // On the device only the title text is found there.
        val titleOnly =
            FakeScreenQuery(
                viewIds = setOf("$youtube:id/tabs_bar_text_tab_view"),
                labels = listOf(NodeLabel("Cocomelon - Nursery Rhymes", ""), NodeLabel("@CoComelon", ""))
            )
        assertTrue(matcher.matches(youtube, titleOnly, listOf("CoComelon")))
        assertFalse(matcher.matches(youtube, titleOnly, listOf("Coco")))
    }

    @Test
    fun `a card's label with more separators still doesn't match`() {
        val watch =
            FakeScreenQuery(
                viewIds = setOf("$youtube:id/video_metadata_layout", "$youtube:id/watch_list"),
                labels = listOf(
                    NodeLabel("", "Some other creator 1.2M subscribers"),
                    NodeLabel("", "Cocomelon - Bath Song - 3 minutes - Cocomelon - Nursery Rhymes - 1M views")
                )
            )
        assertFalse(matcher.matches(youtube, watch, listOf("Cocomelon")))
        val home =
            FakeScreenQuery(
                viewIds = setOf("$youtube:id/tabs_bar_text_tab_view"),
                labels = listOf(NodeLabel("Cocomelon - Bath Song - 3 minutes", ""))
            )
        assertFalse(matcher.matches(youtube, home, listOf("Cocomelon")))
    }
}
