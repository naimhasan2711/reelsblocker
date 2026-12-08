package com.nakibul.hassan.reelsblocker.core.testing

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery

/** Hand-built screen for engine tests; counts lookups so tests can assert the cheap path. */
class FakeScreenQuery(
    var viewIds: Set<String> = emptySet(),
    var texts: Map<String, String> = emptyMap(),
    var descriptions: Map<String, String> = emptyMap(),
    /** Text of editable native fields, for the address-bar fallback. */
    var editableTexts: List<String> = emptyList(),
    /** Compose test tag -> its text, for address bars without a view id (Firefox 160+). */
    var taggedTexts: Map<String, String> = emptyMap(),
    /** HTML element ids present in the page's web view. */
    var webElementIds: Set<String> = emptySet(),
    /** Descriptions of visible nodes, for apps without view ids (Facebook). */
    var visibleDescriptions: List<String> = emptyList()
) : ScreenQuery {
    var lookups: Int = 0
        private set

    override fun hasViewId(fullViewId: String): Boolean {
        lookups++
        return fullViewId in viewIds
    }

    override fun readText(
        fullViewId: String,
        source: TextSource
    ): String? {
        lookups++
        return if (source == TextSource.TEXT) texts[fullViewId] else descriptions[fullViewId]
    }

    override fun findTaggedText(tags: Set<String>): String? {
        lookups++
        return tags.firstNotNullOfOrNull { taggedTexts[it] }
    }

    override fun hasWebElementId(ids: Set<String>): Boolean {
        lookups++
        return ids.any { it in webElementIds }
    }

    override fun hasDescription(description: String): Boolean {
        lookups++
        return description in visibleDescriptions
    }

    override fun findDescription(text: String): String? {
        lookups++
        return visibleDescriptions.firstOrNull { it.contains(text, ignoreCase = true) }
    }

    override fun findEditableText(accept: (String) -> Boolean): String? {
        lookups++
        return editableTexts.firstOrNull(accept)
    }
}
