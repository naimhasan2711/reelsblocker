package com.nakibul.hassan.reelsblocker.core.common.dispatchers

import javax.inject.Qualifier

/** Coroutine dispatchers injected by qualifier so tests can substitute a test dispatcher. */
enum class ReelsDispatcher {
    /** CPU-bound work. */
    Default,

    /** Disk / network. */
    IO,

    /**
     * Single thread dedicated to accessibility-event evaluation (ARCHITECTURE §3, brief §3.3).
     * Keeps the main thread free and makes engine state confinement trivial.
     */
    Evaluator
}

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Dispatcher(val dispatcher: ReelsDispatcher)

/** Application-wide scope for work that must outlive a screen (e.g. persisting a counter). */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope
