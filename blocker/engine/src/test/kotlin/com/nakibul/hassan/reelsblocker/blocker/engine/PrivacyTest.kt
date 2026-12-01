package com.nakibul.hassan.reelsblocker.blocker.engine

import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Detection
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Fingerprint
import com.nakibul.hassan.reelsblocker.blocker.engine.track.TrackerEvent
import com.nakibul.hassan.reelsblocker.blocker.engine.url.UrlMatch
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import com.nakibul.hassan.reelsblocker.core.model.UsageEvent
import kotlin.reflect.KClass
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Guards THREAT_MODEL I1/I2: values that leave the engine or get persisted must not be able to carry
 * screen text, URLs, titles or video IDs. A String field added to one of these types fails here.
 */
class PrivacyTest {
    private fun stringFields(type: KClass<*>): List<String> =
        type.java.declaredFields
            .filter { it.type == String::class.java && !java.lang.reflect.Modifier.isStatic(it.modifiers) }
            .map { "${type.simpleName}.${it.name}" }

    @Test
    fun `engine outputs and persisted usage hold no strings`() {
        val types =
            listOf(
                Detection::class,
                Fingerprint::class,
                EngineOutput::class,
                TrackerEvent.WatchTime::class,
                UsageCounter::class,
                UsageEvent.WatchTime::class
            )
        assertEquals(emptyList<String>(), types.flatMap(::stringFields))
    }

    @Test
    fun `the only string a URL match carries is the in-memory Short ID`() {
        assertEquals(listOf("UrlMatch.shortId"), stringFields(UrlMatch::class))
    }
}
