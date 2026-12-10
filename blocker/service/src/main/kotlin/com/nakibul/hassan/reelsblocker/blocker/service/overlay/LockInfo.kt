package com.nakibul.hassan.reelsblocker.blocker.service.overlay

import java.time.Duration

/** Snapshot of the active lock; `remaining` is as of the moment the state was computed. */
data class LockInfo(
    val remaining: Duration,
    /** The whole app is locked, not only its Shorts or Reels (YouTube's "lock all YouTube"). */
    val lockAllYouTube: Boolean,
    /** A child's phone (ADR-055): the title speaks to the child. */
    val forChild: Boolean = false
)
