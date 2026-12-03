package com.nakibul.hassan.reelsblocker.core.network

import java.util.Base64

/**
 * Public halves of the rules-signing keys (Ed25519, raw 32 bytes). The private key lives offline
 * with the maintainer (scripts/rules/sign_rules.py). To rotate: add the new key here and ship the
 * app, then sign with the new key id; remove the old key one release later.
 */
object RulesPublicKeys {
    val all: Map<String, ByteArray> =
        mapOf(
            "rules-2026-12" to "2BuTvR47Bbi60xTZ0t4mHBSDJY5gKpDBJl/sfX8FIEA="
        ).mapValues { (_, key) -> Base64.getDecoder().decode(key) }
}
