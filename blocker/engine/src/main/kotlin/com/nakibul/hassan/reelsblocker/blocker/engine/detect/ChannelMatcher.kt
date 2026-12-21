package com.nakibul.hassan.reelsblocker.blocker.engine.detect

import com.nakibul.hassan.reelsblocker.blocker.engine.screen.NodeLabel
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery

/**
 * Finds a blocked channel on a YouTube app screen (ADR-073). YouTube exposes a channel's display
 * name, not its @handle, and only in a few places:
 * - a video page: the owner's avatar, described as "<name> 6.77M subscribers";
 * - a channel page: the top bar's title text "<name>", and the header "<name>, Verified".
 *
 * Feed cards also mention channels ("<title> - 0:19 - <name>, Verified - …"), so only labels that
 * *start* with the name count, and after the name at most one " - " may follow, as part of the
 * channel's own name ("Cocomelon - Nursery Rhymes" for "Cocomelon"). Cards carry several, which
 * keeps a recommended video from a blocked channel from closing the video above it. Returns a
 * yes/no only; names never leave here.
 */
class ChannelMatcher {
    fun matches(
        packageName: String,
        query: ScreenQuery,
        channels: List<String>
    ): Boolean {
        if (channels.isEmpty()) return false
        val watchPage = query.hasViewId("$packageName:id/$WATCH_METADATA")
        val channelPage = !watchPage && query.hasViewId("$packageName:id/$CHANNEL_TABS")
        if (watchPage) {
            // One bounded walk for every name: the platform search doesn't find the avatar here.
            val labels = query.labelsUnder("$packageName:id/$WATCH_LIST")
            return channels.any { name -> labels.any { isOwnerLabel(it.description, name) } }
        }
        if (!channelPage) return false
        return channels.any { name -> query.findLabels(name).any { isChannelHeader(it, name) } }
    }

    /**
     * "<name> 6.77M subscribers" or "<name>, Verified": the name, then nothing, a comma, or a space and
     * the subscriber count's first digit. A longer name that merely starts with it ("Mr" in
     * "Mr Beast 300M subscribers") isn't a match, but the rest of a dashed name is: "Cocomelon"
     * matches "Cocomelon - Nursery Rhymes, Official Artist Channel 204M subscribers" (vivo, ADR-073).
     */
    private fun isOwnerLabel(
        value: String,
        name: String
    ): Boolean {
        if (!value.startsWith(name, ignoreCase = true)) return false
        val rest = value.substring(name.length)
        if (rest.startsWith(CARD_SEPARATOR)) {
            val more = rest.substring(CARD_SEPARATOR.length)
            return more.isNotBlank() && CARD_SEPARATOR !in more
        }
        if (CARD_SEPARATOR in rest) return false
        return rest.isEmpty() || rest.startsWith(',') || (rest.startsWith(' ') && rest.getOrNull(1)?.isDigit() == true)
    }

    private fun isChannelHeader(
        label: NodeLabel,
        name: String
    ): Boolean =
        label.text.equals(name, ignoreCase = true) ||
            isDashedTitle(label.text, name) ||
            isOwnerLabel(label.description, name)

    /**
     * The header title of a dashed channel name, "Cocomelon - Nursery Rhymes" for "CoComelon": the
     * platform search finds this text but not the header's description on that page (vivo, ADR-073).
     */
    private fun isDashedTitle(
        text: String,
        name: String
    ): Boolean {
        if (!text.startsWith(name + CARD_SEPARATOR, ignoreCase = true)) return false
        val more = text.substring(name.length + CARD_SEPARATOR.length)
        return more.isNotBlank() && CARD_SEPARATOR !in more
    }

    private companion object {
        /** The metadata panel under the player: present on a video page, gone in the mini player. */
        const val WATCH_METADATA = "video_metadata_layout"

        /** The list under the player: title row, owner row, comments teaser, then recommendations. */
        const val WATCH_LIST = "watch_list"

        /** The Home / Videos / Playlists tabs of a channel page (the home feed's chips share it). */
        const val CHANNEL_TABS = "tabs_bar_text_tab_view"
        const val CARD_SEPARATOR = " - "
    }
}
