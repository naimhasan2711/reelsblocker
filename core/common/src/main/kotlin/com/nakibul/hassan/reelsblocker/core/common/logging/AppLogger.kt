package com.nakibul.hassan.reelsblocker.core.common.logging

/**
 * Logging facade. The release binding is [NoOpLogger]; a Logcat-backed binding exists only in the
 * debug source set. Messages are lambdas so release builds never even build the string.
 *
 * Privacy rule (THREAT_MODEL I1): never pass screen text, URLs, titles, or user input to a logger.
 */
interface AppLogger {
    fun debug(
        tag: String,
        message: () -> String
    )

    fun warn(
        tag: String,
        throwable: Throwable? = null,
        message: () -> String
    )

    fun error(
        tag: String,
        throwable: Throwable? = null,
        message: () -> String
    )
}

/** Release logger: drops everything without evaluating message lambdas. */
object NoOpLogger : AppLogger {
    override fun debug(
        tag: String,
        message: () -> String
    ) = Unit

    override fun warn(
        tag: String,
        throwable: Throwable?,
        message: () -> String
    ) = Unit

    override fun error(
        tag: String,
        throwable: Throwable?,
        message: () -> String
    ) = Unit
}
