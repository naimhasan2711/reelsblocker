package com.nakibul.hassan.reelsblocker.blocker.engine.screen

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import java.time.Duration

/** Accessibility event types the service forwards (brief §3.3). */
enum class EventKind {
    WINDOW_STATE_CHANGED,
    WINDOW_CONTENT_CHANGED,
    VIEW_SCROLLED,

    /** Synthetic: the engine asked to look again (dwell timer or escalation re-check). */
    RECHECK
}

/**
 * Scroll position from `TYPE_VIEW_SCROLLED`. In a paged feed the event reports the first/last
 * visible item; a settled page shows exactly one item, so `fromIndex == toIndex`.
 */
data class ScrollInfo(val fromIndex: Int, val toIndex: Int, val itemCount: Int) {
    val isSettled: Boolean get() = fromIndex >= 0 && fromIndex == toIndex
}

/** Event metadata only — never screen content. [at] is elapsed realtime. */
data class ScreenEvent(
    val packageName: String,
    val kind: EventKind,
    val at: Duration,
    /** Only for scroll events from one of the target's feed containers. */
    val scroll: ScrollInfo? = null,
    /**
     * How late this event reached the engine (system delivery plus our queue). On slow phones it
     * can be most of a second; escalation waits longer then (ADR-071).
     */
    val lag: Duration = Duration.ZERO
)

/**
 * Read-only, lazy view of the current window, implemented by the service adapter over
 * `AccessibilityNodeInfo` (view-ID lookups only, never a full-tree walk) and by test fixtures.
 * Strings returned here stay inside the engine for the duration of one evaluation and are never
 * stored, logged or sent (THREAT_MODEL I1).
 */
interface ScreenQuery {
    fun hasViewId(fullViewId: String): Boolean

    /** First non-empty [source] value on the node with [fullViewId] or its close descendants (depth ≤ 2). */
    fun readText(
        fullViewId: String,
        source: TextSource
    ): String?

    /**
     * Fallback for browsers whose address-bar id is unknown or renamed: the first editable *native*
     * text field whose text satisfies [accept]. Implementations walk a bounded number of nodes and
     * never enter web content, so a URL typed into a web page can't trigger blocking.
     */
    fun findEditableText(accept: (String) -> Boolean): String? = null

    /** Text (or, if empty, description) of the first native node carrying one of [tags] as its id. */
    fun findTaggedText(tags: Set<String>): String? = null

    /**
     * True when the page inside the window's web view has an element with one of these HTML [ids].
     * Only element ids are compared; page text is never read (ADR-046).
     */
    fun hasWebElementId(ids: Set<String>): Boolean = false

    /** True when a visible native node's accessibility description is exactly [description] (ADR-058). */
    fun hasDescription(description: String): Boolean = false

    /** The first visible native node description that contains [text] (ADR-058). */
    fun findDescription(text: String): String? = null

    /**
     * Text and description of every visible native node whose text or description contains [text],
     * ignoring case: the platform's own search, no tree walk in our code (blocked channels, ADR-073).
     */
    fun findLabels(text: String): List<NodeLabel> = emptyList()

    /**
     * Text and description of the visible native nodes under the node with [fullViewId], breadth-first
     * over a bounded number of nodes. For labels the platform search misses: YouTube's video page
     * describes the owner's avatar in a way `findAccessibilityNodeInfosByText` doesn't see (ADR-073).
     */
    fun labelsUnder(fullViewId: String): List<NodeLabel> = emptyList()
}

/** What one node shows: its text and its accessibility description (either may be empty). */
data class NodeLabel(val text: String, val description: String)
