package com.nakibul.hassan.reelsblocker.core.testing.fixtures

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.NodeLabel
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * A [ScreenQuery] over a `uiautomator dump` XML file, so detectors run against real screens
 * without a device (brief §5.3). Mirrors the service adapter's lookup semantics.
 */
class UiAutomatorScreen private constructor(private val nodes: List<FixtureNode>) : ScreenQuery {
    data class FixtureNode(
        val resourceId: String,
        val text: String,
        val contentDescription: String,
        val packageName: String,
        val children: List<FixtureNode>
    )

    /** Package that owns most nodes (the foreground app). */
    val foregroundPackage: String =
        nodes
            .flatMap { it.flatten() }
            .groupingBy { it.packageName }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            .orEmpty()

    override fun hasViewId(fullViewId: String): Boolean = nodes.any { root ->
        root.flatten().any {
            it.resourceId ==
                fullViewId
        }
    }

    override fun readText(
        fullViewId: String,
        source: TextSource
    ): String? =
        nodes
            .asSequence()
            .flatMap { it.flatten() }
            .filter { it.resourceId == fullViewId }
            .firstNotNullOfOrNull { firstValue(it, source, depth = 0) }

    private fun firstValue(
        node: FixtureNode,
        source: TextSource,
        depth: Int
    ): String? {
        val own = if (source == TextSource.TEXT) node.text else node.contentDescription
        if (own.isNotEmpty()) return own
        if (depth >= MAX_DEPTH) return null
        return node.children.firstNotNullOfOrNull { firstValue(it, source, depth + 1) }
    }

    override fun hasDescription(description: String): Boolean =
        nodes.any { root -> root.flatten().any { it.contentDescription == description } }

    override fun findDescription(text: String): String? =
        nodes
            .asSequence()
            .flatMap { it.flatten() }
            .map { it.contentDescription }
            .firstOrNull { it.contains(text, ignoreCase = true) }

    override fun findLabels(text: String): List<NodeLabel> =
        nodes
            .flatMap { it.flatten() }
            .filter {
                it.text.contains(text, ignoreCase = true) ||
                    it.contentDescription.contains(text, ignoreCase = true)
            }
            .map { NodeLabel(it.text, it.contentDescription) }

    override fun labelsUnder(fullViewId: String): List<NodeLabel> =
        nodes
            .flatMap { it.flatten() }
            .firstOrNull { it.resourceId == fullViewId }
            ?.flatten()
            .orEmpty()
            .filter { it.text.isNotEmpty() || it.contentDescription.isNotEmpty() }
            .map { NodeLabel(it.text, it.contentDescription) }

    private fun FixtureNode.flatten(): List<FixtureNode> = listOf(this) + children.flatMap { it.flatten() }

    companion object {
        private const val MAX_DEPTH = 2

        fun fromResource(path: String): UiAutomatorScreen {
            val stream =
                checkNotNull(UiAutomatorScreen::class.java.getResourceAsStream(path)) { "fixture not found: $path" }
            val factory =
                DocumentBuilderFactory.newInstance().apply {
                    // Fixtures are trusted test data, but keep XXE off anyway.
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                    isExpandEntityReferences = false
                }
            val document = stream.use { factory.newDocumentBuilder().parse(it) }
            return UiAutomatorScreen(document.documentElement.childElements().map(::toNode))
        }

        private fun toNode(element: Element): FixtureNode =
            FixtureNode(
                resourceId = element.getAttribute("resource-id"),
                text = element.getAttribute("text"),
                contentDescription = element.getAttribute("content-desc"),
                packageName = element.getAttribute("package"),
                children = element.childElements().map(::toNode)
            )

        private fun Element.childElements(): List<Element> =
            (0 until childNodes.length)
                .map { childNodes.item(it) }
                .filter { it.nodeType == Node.ELEMENT_NODE && it.nodeName == "node" }
                .map { it as Element }
    }
}
