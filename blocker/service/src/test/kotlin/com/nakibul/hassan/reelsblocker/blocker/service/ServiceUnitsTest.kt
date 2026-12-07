package com.nakibul.hassan.reelsblocker.blocker.service

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import com.nakibul.hassan.reelsblocker.blocker.service.health.AccessibilityProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.blocker.service.health.ServiceHealthTracker
import com.nakibul.hassan.reelsblocker.blocker.service.screen.AccessibilityScreenQuery
import com.nakibul.hassan.reelsblocker.blocker.service.screen.NodeView
import java.io.File
import java.time.Duration
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceUnitsTest {
    // Mirrors every NodeView property as a defaulted constructor parameter, so tests name only what matters.
    @Suppress("LongParameterList")
    private class FakeNode(
        override val text: CharSequence? = null,
        override val contentDescription: CharSequence? = null,
        private val children: List<FakeNode> = emptyList(),
        private val index: Map<String, List<FakeNode>> = emptyMap(),
        override val isEditable: Boolean = false,
        override val className: CharSequence? = null,
        override val viewId: String? = null,
        override val isVisibleToUser: Boolean = true
    ) : NodeView {
        var released = 0
        var lookups = 0
        override val childCount: Int get() = children.size

        override fun child(index: Int): NodeView? = children.getOrNull(index)

        override fun findByViewId(fullViewId: String): List<NodeView> {
            lookups++
            return index[fullViewId].orEmpty()
        }

        override fun release() {
            released++
        }
    }

    @Test
    fun `views kept alive off screen don't count, but are still released`() {
        val hiddenReels = FakeNode(isVisibleToUser = false)
        val root = FakeNode(index = mapOf("com.instagram.android:id/clips_viewer_view_pager" to listOf(hiddenReels)))
        val query = AccessibilityScreenQuery(root)
        assertFalse(query.hasViewId("com.instagram.android:id/clips_viewer_view_pager"))
        query.close()
        assertEquals(1, hiddenReels.released)
    }

    @Test
    fun `query looks up ids once, reads close descendants and releases every node`() {
        val deep = FakeNode(contentDescription = "too deep")
        val grandchild = FakeNode(contentDescription = "0 minutes 3 seconds of 0 minutes 48 seconds")
        val bar = FakeNode(children = listOf(FakeNode(children = listOf(grandchild))))
        val hidden = FakeNode(children = listOf(FakeNode(children = listOf(FakeNode(children = listOf(deep))))))
        val url = FakeNode(text = "m.youtube.com/shorts/x")
        val root =
            FakeNode(index = mapOf("bar" to listOf(bar), "hidden" to listOf(hidden), "url" to listOf(url)))
        val query = AccessibilityScreenQuery(root)

        assertTrue(query.hasViewId("bar"))
        assertTrue(query.hasViewId("bar"))
        assertFalse(query.hasViewId("missing"))
        assertEquals(2, root.lookups) // "bar" cached
        assertEquals("0 minutes 3 seconds of 0 minutes 48 seconds", query.readText("bar", TextSource.CONTENT_DESC))
        assertNull(query.readText("hidden", TextSource.CONTENT_DESC)) // depth limit 2
        assertEquals("m.youtube.com/shorts/x", query.readText("url", TextSource.TEXT))
        assertNull(query.readText("url", TextSource.CONTENT_DESC))
        query.close()
        listOf(root, bar, grandchild, url).forEach { assertEquals(1, it.released) }
        assertEquals(0, deep.released)
    }

    @Test
    fun `health tracker publishes p95 and flags repeated escalation failures`() {
        val tracker = ServiceHealthTracker()
        repeat(19) { tracker.recordEvaluation(1_000_000) }
        assertNull(tracker.runtime.value.evaluationP95)
        tracker.recordEvaluation(9_000_000)
        assertEquals(Duration.ofMillis(1), tracker.runtime.value.evaluationP95)
        repeat(400) { tracker.recordEvaluation(2_000_000) }
        assertEquals(Duration.ofMillis(2), tracker.runtime.value.evaluationP95)

        tracker.onEscalationExhausted()
        assertFalse(tracker.runtime.value.detectionNeedsUpdate)
        tracker.onEscalationExhausted()
        assertTrue(tracker.runtime.value.detectionNeedsUpdate)
        tracker.onRulesChanged()
        assertFalse(tracker.runtime.value.detectionNeedsUpdate)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `health repository combines settings state with the running service`() =
        runTest(UnconfinedTestDispatcher()) {
            var enabled = false
            var exempt = false
            val tracker = ServiceHealthTracker()
            val repository = AccessibilityProtectionHealthRepository({ enabled }, { exempt }, tracker, backgroundScope)
            assertFalse(repository.health.value.serviceEnabled)
            assertTrue(repository.health.value.batteryRestricted)
            enabled = true
            exempt = true
            repository.refresh()
            assertTrue(repository.health.value.serviceEnabled)
            assertFalse(repository.health.value.batteryRestricted)
            assertFalse(repository.health.value.isHealthy)
            tracker.onConnected()
            assertTrue(repository.health.value.isHealthy)
        }

    @Test
    fun `static accessibility config lists exactly the bundled rule packages`() {
        val file = File("src/main/res/xml/accessibility_config.xml")
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val listed = root.getAttribute("android:packageNames").split(",").toSet()
        assertEquals(BundledRules.load().packages, listed)
        assertEquals("false", root.getAttribute("android:isAccessibilityTool"))
        assertTrue(root.getAttribute("android:accessibilityFlags").contains("flagReportViewIds"))
    }

    @Test
    fun editableFallbackSkipsWebContentAndReleasesNodes() {
        val inPage = FakeNode(text = "youtube.com/shorts/in-page", isEditable = true)
        val web = FakeNode(className = "android.webkit.WebView", children = listOf(inPage))
        val search = FakeNode(text = "youtube recipes", isEditable = false)
        val bar = FakeNode(text = "m.youtube.com/shorts/abc", isEditable = true, className = "android.widget.EditText")
        val root = FakeNode(children = listOf(web, FakeNode(children = listOf(search, bar))))
        val query = AccessibilityScreenQuery(root)
        assertEquals("m.youtube.com/shorts/abc", query.findEditableText { it.contains("youtu") })
        assertEquals(null, AccessibilityScreenQuery(FakeNode(children = listOf(web))).findEditableText { true })
        query.close()
        assertTrue(bar.released == 1 && root.released == 1)
        assertEquals(0, inPage.released) // never obtained: the WebView was not entered
    }

    @Test
    fun taggedTextAndWebIdsAreFoundWithoutReadingPageText() {
        val tagged = FakeNode(contentDescription = " m.youtube.com/shorts/abc. Search", viewId = "ADDRESSBAR_URL_BOX")
        val shortsNode = FakeNode(text = "page text is never read", viewId = "player-shorts-container")
        val web =
            FakeNode(
                className = "android.webkit.WebView",
                children = listOf(FakeNode(viewId = "app", children = listOf(shortsNode)))
            )
        val root = FakeNode(children = listOf(FakeNode(children = listOf(tagged)), web))
        val query = AccessibilityScreenQuery(root)
        assertEquals(" m.youtube.com/shorts/abc. Search", query.findTaggedText(setOf("ADDRESSBAR_URL_BOX")))
        assertTrue(query.hasWebElementId(setOf("player-shorts-container")))
        assertFalse(query.hasWebElementId(setOf("watch7-content")))
        assertEquals(null, query.findTaggedText(setOf("missing")))
        // Tags inside web content are not address bars.
        assertEquals(
            null,
            AccessibilityScreenQuery(FakeNode(children = listOf(web))).findTaggedText(setOf("player-shorts-container"))
        )
        assertFalse(AccessibilityScreenQuery(FakeNode()).hasWebElementId(setOf("shorts-video")))
        query.close()
    }
}
