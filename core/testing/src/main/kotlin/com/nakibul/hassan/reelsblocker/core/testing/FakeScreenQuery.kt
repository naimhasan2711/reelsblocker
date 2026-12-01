package com.nakibul.hassan.reelsblocker.core.testing

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery

/** Hand-built screen for engine tests; counts lookups so tests can assert the cheap path. */
class FakeScreenQuery(
    var viewIds: Set<String> = emptySet(),
    var texts: Map<String, String> = emptyMap(),
    var descriptions: Map<String, String> = emptyMap(),
    /** Text of editable native fields, for the address-bar fallback. */
    var editableTexts: List<String> = emptyList()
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

    override fun findEditableText(accept: (String) -> Boolean): String? {
        lookups++
        return editableTexts.firstOrNull(accept)
    }
}
