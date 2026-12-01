package com.nakibul.hassan.reelsblocker.blocker.service.screen

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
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

    fun child(index: Int): NodeView?

    fun findByViewId(fullViewId: String): List<NodeView>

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

    override fun hasViewId(fullViewId: String): Boolean = find(fullViewId).isNotEmpty()

    override fun readText(
        fullViewId: String,
        source: TextSource
    ): String? = find(fullViewId).firstNotNullOfOrNull { firstValue(it, source, depth = 0) }

    override fun close() {
        obtained.forEach { it.release() }
        obtained.clear()
        byId.clear()
    }

    private fun find(fullViewId: String): List<NodeView> =
        byId.getOrPut(fullViewId) { root.findByViewId(fullViewId).also(obtained::addAll) }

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
    }
}

/** [NodeView] backed by a real [AccessibilityNodeInfo]. */
class AndroidNodeView(private val node: AccessibilityNodeInfo) : NodeView {
    override val text: CharSequence? get() = node.text
    override val contentDescription: CharSequence? get() = node.contentDescription
    override val childCount: Int get() = node.childCount

    override fun child(index: Int): NodeView? = node.getChild(index)?.let(::AndroidNodeView)

    override fun findByViewId(fullViewId: String): List<NodeView> =
        node.findAccessibilityNodeInfosByViewId(fullViewId).map(::AndroidNodeView)

    @Suppress("DEPRECATION")
    override fun release() {
        // Nodes are recycled automatically from API 33; earlier versions leak without this.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle()
    }
}
