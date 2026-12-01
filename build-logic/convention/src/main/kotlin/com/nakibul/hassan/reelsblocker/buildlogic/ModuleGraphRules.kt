package com.nakibul.hassan.reelsblocker.buildlogic

/**
 * Allowed project-to-project edges (docs/ARCHITECTURE.md §2.1). Anything not listed is a violation.
 * Test configurations may additionally depend on `:core:testing`.
 */
object ModuleGraphRules {
    private const val TESTING = ":core:testing"

    private val featureAllowed = setOf(":core:domain", ":core:ui", ":core:designsystem", ":core:model")

    private val allowed: Map<String, Set<String>> =
        mapOf(
            ":core:model" to emptySet(),
            ":core:common" to emptySet(),
            ":core:domain" to setOf(":core:model", ":core:common"),
            ":blocker:engine" to setOf(":core:model", ":core:common"),
            ":core:designsystem" to emptySet(),
            ":core:ui" to setOf(":core:designsystem", ":core:model"),
            ":core:security" to setOf(":core:common"),
            ":core:datastore" to setOf(":core:model", ":core:common", ":core:security"),
            ":core:database" to setOf(":core:model", ":core:common"),
            ":core:network" to setOf(":blocker:engine", ":core:model", ":core:common"),
            ":core:data" to
                setOf(
                    ":core:domain",
                    ":core:model",
                    ":core:common",
                    ":core:datastore",
                    ":core:database",
                    ":core:network",
                    ":core:security",
                    ":blocker:engine",
                ),
            ":blocker:service" to
                setOf(
                    ":blocker:engine",
                    ":core:domain",
                    ":core:model",
                    ":core:common",
                    ":core:designsystem",
                ),
            TESTING to setOf(":core:model", ":core:domain", ":core:common", ":blocker:engine"),
        )

    /**
     * @param from the module being checked, e.g. `:feature:home`
     * @param edges pairs of (configuration name, target project path)
     * @return human-readable violations; empty when the module respects the graph
     */
    fun violations(
        from: String,
        edges: Collection<Pair<String, String>>,
    ): List<String> {
        if (from == ":app" || from.startsWith(":benchmark")) return emptyList()
        val permitted =
            when {
                from.startsWith(":feature:") -> featureAllowed
                else -> allowed[from] ?: return listOf("$from has no entry in ModuleGraphRules; add one")
            }
        return edges
            .filterNot { (configuration, to) ->
                to == from || to in permitted || (isTestConfiguration(configuration) && to == TESTING)
            }.map { (configuration, to) -> "$from -> $to (via '$configuration') is not allowed" }
            .distinct()
    }

    fun isTestConfiguration(name: String): Boolean = name.startsWith("test") || name.contains("Test")
}
