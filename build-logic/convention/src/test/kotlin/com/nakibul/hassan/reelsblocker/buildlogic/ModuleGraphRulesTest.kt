package com.nakibul.hassan.reelsblocker.buildlogic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModuleGraphRulesTest {
    @Test
    fun `feature may depend on allowed core modules`() {
        val edges = listOf("implementation" to ":core:domain", "implementation" to ":core:ui")
        assertTrue(ModuleGraphRules.violations(":feature:home", edges).isEmpty())
    }

    @Test
    fun `feature must not depend on another feature`() {
        val result = ModuleGraphRules.violations(":feature:home", listOf("implementation" to ":feature:stats"))
        assertEquals(1, result.size)
    }

    @Test
    fun `feature must not depend on core data`() {
        val result = ModuleGraphRules.violations(":feature:home", listOf("implementation" to ":core:data"))
        assertEquals(1, result.size)
    }

    @Test
    fun `engine must stay independent of android modules`() {
        val result = ModuleGraphRules.violations(":blocker:engine", listOf("api" to ":core:datastore"))
        assertEquals(1, result.size)
    }

    @Test
    fun `core testing allowed only from test configurations`() {
        assertTrue(ModuleGraphRules.violations(":core:domain", listOf("testImplementation" to ":core:testing")).isEmpty())
        assertEquals(1, ModuleGraphRules.violations(":core:domain", listOf("implementation" to ":core:testing")).size)
    }

    @Test
    fun `unknown module is reported`() {
        assertEquals(1, ModuleGraphRules.violations(":core:unknown", emptyList()).size)
    }

    @Test
    fun `app may depend on anything`() {
        assertTrue(ModuleGraphRules.violations(":app", listOf("implementation" to ":feature:home")).isEmpty())
    }
}
