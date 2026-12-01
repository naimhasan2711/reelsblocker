package com.nakibul.hassan.reelsblocker.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

/** Fails the build when a module depends on a module the architecture forbids. */
@CacheableTask
abstract class CheckModuleGraphTask : DefaultTask() {
    @get:Input
    abstract val projectPath: Property<String>

    /** Encoded as "configuration|:target:path". */
    @get:Input
    abstract val edges: ListProperty<String>

    @get:OutputFile
    abstract val reportFile: RegularFileProperty

    @TaskAction
    fun check() {
        val pairs = edges.get().map { it.substringBefore('|') to it.substringAfter('|') }
        val violations = ModuleGraphRules.violations(projectPath.get(), pairs)
        val report = reportFile.get().asFile
        report.parentFile.mkdirs()
        if (violations.isNotEmpty()) {
            report.writeText(violations.joinToString("\n"))
            throw GradleException("Module graph violations:\n" + violations.joinToString("\n") { "  - $it" })
        }
        report.writeText("OK")
    }
}
