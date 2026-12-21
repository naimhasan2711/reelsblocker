package com.nakibul.hassan.reelsblocker.blocker.service.screen

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.NodeLabel
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery

/** A screen query that must be closed to release the accessibility nodes it obtained. */
interface ClosableScreenQuery :
    ScreenQuery,
    AutoCloseable

/** Minimal node surface the query needs; lets the lookup logic be tested without a device. */
interface NodeView {
    val text: CharSequence?
    val contentDescription: CharSequence?
    val childCount: Int
    val isEditable: Boolean get() = false
    val className: CharSequence? get() = null

    /** False for views kept alive off screen, e.g. a hidden tab's layout. */
    val isVisibleToUser: Boolean get() = true

    /** View id: "package:id/name" for views, the tag for Compose nodes, the HTML id for web nodes. */
    val viewId: String? get() = null

    fun child(index: Int): NodeView?

    fun findByViewId(fullViewId: String): List<NodeView>

    /** Nodes whose text or description contains [text], ignoring case (the platform's own search). */
    fun findByText(text: String): List<NodeView> = emptyList()

    fun release()
}

/**
 * [ScreenQuery] over the live window (ADR-031). Only targeted `findAccessibilityNodeInfosByViewId`
 * lookups plus a bounded (depth ≤ 2) child walk under a matched node — never a full-tree walk
 * (brief §3.3). Results are cached for one evaluation and every node is released on [close].
 * Text read here is returned to the engine and never stored (THREAT_MODEL I1).
 */
class AccessibilityScreenQuery(private val root: NodeView) : ClosableScreenQuery {
    private val obtained = mutableListOf(root)
    private val byId = HashMap<String, List<NodeView>>()
    private val byText = HashMap<String, List<NodeView>>()

    override fun hasViewId(fullViewId: String): Boolean = find(fullViewId).isNotEmpty()

    override fun readText(
        fullViewId: String,
        source: TextSource
    ): String? = find(fullViewId).firstNotNullOfOrNull { firstValue(it, source, depth = 0) }

    /**
     * Breadth-first over at most [MAX_SCAN_NODES] nodes, never descending into a WebView (web page
     * content). Only runs when no known address-bar id matched, i.e. for unverified browsers.
     */
    override fun findEditableText(accept: (String) -> Boolean): String? {
        val queue = ArrayDeque<NodeView>().apply { add(root) }
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_SCAN_NODES) {
            val node = queue.removeFirst()
            visited++
            if (node.className?.contains(WEB_VIEW) == true) continue
            val text = node.text?.toString()
            if (node.isEditable && !text.isNullOrEmpty() && accept(text)) return text
            for (index in 0 until node.childCount) {
                node.child(index)?.let {
                    obtained += it
                    queue.add(it)
                }
            }
        }
        return null
    }

    /** Bounded breadth-first walk over native views for a Compose test tag (Firefox's address bar). */
    override fun findTaggedText(tags: Set<String>): String? {
        val node = walk(skipWebViews = true) { it.viewId in tags } ?: return null
        return node.text?.toString()?.takeIf { it.isNotBlank() }
            ?: node.contentDescription?.toString()?.takeIf { it.isNotBlank() }
    }

    /**
     * Finds the window's web view, then walks at most [MAX_WEB_NODES] of its nodes comparing only their
     * HTML element ids with [ids]. Text is never read (ADR-046).
     */
    override fun hasWebElementId(ids: Set<String>): Boolean {
        val webView = walk(skipWebViews = false) { it.className?.contains(WEB_VIEW) == true } ?: return false
        val queue = ArrayDeque<NodeView>().apply { add(webView) }
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_WEB_NODES) {
            val node = queue.removeFirst()
            visited++
            if (node.viewId in ids) return true
            enqueueChildren(node, queue)
        }
        return false
    }

    private fun walk(
        skipWebViews: Boolean,
        match: (NodeView) -> Boolean
    ): NodeView? {
        val queue = ArrayDeque<NodeView>().apply { add(root) }
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_SCAN_NODES) {
            val node = queue.removeFirst()
            visited++
            if (match(node)) return node
            if (skipWebViews && node.className?.contains(WEB_VIEW) == true) continue
            enqueueChildren(node, queue)
        }
        return null
    }

    private fun enqueueChildren(
        node: NodeView,
        queue: ArrayDeque<NodeView>
    ) {
        for (index in 0 until node.childCount) {
            node.child(index)?.let {
                obtained += it
                queue.add(it)
            }
        }
    }

    /**
     * Uses the platform's own text search (no tree walk in our code), then keeps exact matches. For
     * apps such as Facebook that strip view ids (ADR-058).
     */
    override fun hasDescription(description: String): Boolean =
        findText(description).any { it.contentDescription?.toString() == description }

    override fun findDescription(text: String): String? =
        findText(text).firstNotNullOfOrNull { node ->
            node.contentDescription?.toString()?.takeIf { it.contains(text, ignoreCase = true) }
        }

    override fun findLabels(text: String): List<NodeLabel> =
        findText(text).map { NodeLabel(it.text?.toString().orEmpty(), it.contentDescription?.toString().orEmpty()) }

    /** Breadth-first under the id's first visible node, at most [MAX_SCAN_NODES] nodes, no web views. */
    override fun labelsUnder(fullViewId: String): List<NodeLabel> {
        val start = find(fullViewId).firstOrNull() ?: return emptyList()
        val labels = mutableListOf<NodeLabel>()
        val queue = ArrayDeque<NodeView>().apply { add(start) }
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_SCAN_NODES) {
            val node = queue.removeFirst()
            visited++
            if (node.className?.contains(WEB_VIEW) == true || !node.isVisibleToUser) continue
            val text = node.text?.toString().orEmpty()
            val description = node.contentDescription?.toString().orEmpty()
            if (text.isNotEmpty() || description.isNotEmpty()) labels += NodeLabel(text, description)
            enqueueChildren(node, queue)
        }
        return labels
    }

    private fun findText(text: String): List<NodeView> =
        byText.getOrPut(text) {
            root.findByText(text).also(obtained::addAll).filter { it.isVisibleToUser }
        }

    override fun close() {
        obtained.forEach { it.release() }
        obtained.clear()
        byId.clear()
        byText.clear()
    }

    /**
     * Only views the user can see. Instagram keeps the Reels tab's layout alive (hidden) after
     * switching to another tab; counting it would keep "detecting" Reels on the feed and escalate
     * until Instagram is closed (device-verified on a vivo, 2026-12-07).
     */
    private fun find(fullViewId: String): List<NodeView> =
        byId.getOrPut(fullViewId) {
            root.findByViewId(fullViewId).also(obtained::addAll).filter { it.isVisibleToUser }
        }

    private fun firstValue(
        node: NodeView,
        source: TextSource,
        depth: Int
    ): String? {
        val own = (if (source == TextSource.TEXT) node.text else node.contentDescription)?.toString()
        if (!own.isNullOrEmpty() || depth >= MAX_DEPTH) return own?.takeIf { it.isNotEmpty() }
        // Lazy: children are obtained (and later released) only until the first match.
        return (0 until node.childCount)
            .asSequence()
            .mapNotNull { index -> node.child(index)?.also { obtained += it } }
            .firstNotNullOfOrNull { child -> firstValue(child, source, depth + 1) }
    }

    private companion object {
        const val MAX_DEPTH = 2
        const val MAX_SCAN_NODES = 200
        const val MAX_WEB_NODES = 600
        const val WEB_VIEW = "WebView"
    }
}

/** [NodeView] backed by a real [AccessibilityNodeInfo]. */
class AndroidNodeView(private val node: AccessibilityNodeInfo) : NodeView {
    override val text: CharSequence? get() = node.text
    override val contentDescription: CharSequence? get() = node.contentDescription
    override val childCount: Int get() = node.childCount
    override val isEditable: Boolean get() = node.isEditable
    override val className: CharSequence? get() = node.className
    override val isVisibleToUser: Boolean get() = node.isVisibleToUser

    override val viewId: String? get() = node.viewIdResourceName

    override fun child(index: Int): NodeView? = node.getChild(index)?.let(::AndroidNodeView)

    override fun findByViewId(fullViewId: String): List<NodeView> =
        node.findAccessibilityNodeInfosByViewId(fullViewId).map(::AndroidNodeView)

    override fun findByText(text: String): List<NodeView> =
        node.findAccessibilityNodeInfosByText(text).map(::AndroidNodeView)

    @Suppress("DEPRECATION")
    override fun release() {
        // Nodes are recycled automatically from API 33; earlier versions leak without this.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle()
    }
}
