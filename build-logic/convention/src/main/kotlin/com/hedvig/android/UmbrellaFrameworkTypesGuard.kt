package com.hedvig.android

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.register
import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.jetbrains.kotlin.gradle.plugin.mpp.Framework

private val declaration = Regex("""^@(?:interface|protocol) (\w+)(?:\s*[:<]|\s*$)""")

/**
 * The Objective-C class and protocol names [header] declares, sorted. Forward declarations (`@class`, `@protocol A, B;`)
 * and categories (`@interface A (Extensions)`) are left out, since each names a type declared elsewhere in the header.
 */
fun frameworkTypeNames(header: String): List<String> = header.lineSequence()
  .mapNotNull { declaration.find(it)?.groupValues?.get(1) }
  .distinct()
  .sorted()
  .toList()

/**
 * Registers `checkUmbrellaFrameworkTypes`, which fails when the Objective-C types in [framework]'s header differ from the
 * list checked in at `framework-types.txt`, and `updateUmbrellaFrameworkTypes`, which rewrites that list.
 *
 * Kotlin/Native exports every type an exported module's public API reaches, so a new property of a library type can
 * silently add a whole library to the iOS header and binary. Linking needs macOS, so the check is not part of `check`:
 * the iOS shared code workflow runs it after it links the framework.
 */
fun Project.registerUmbrellaFrameworkTypesGuard(framework: Framework) {
  val expected = layout.projectDirectory.file("framework-types.txt")
  val header = framework.linkTaskProvider.map { File(it.outputFile.get(), "Headers/${framework.baseName}.h") }
  tasks.register<CheckUmbrellaFrameworkTypesTask>("checkUmbrellaFrameworkTypes") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Fails when the framework header's Objective-C types differ from framework-types.txt."
    dependsOn(framework.linkTaskProvider)
    headerFile.fileProvider(header)
    expectedFile.set(expected)
    marker.set(layout.buildDirectory.file("checkUmbrellaFrameworkTypes/ok"))
  }
  tasks.register("updateUmbrellaFrameworkTypes") {
    description = "Rewrites framework-types.txt from the framework header."
    dependsOn(framework.linkTaskProvider)
    val headerProvider = header
    val expectedFile = expected.asFile
    doLast {
      expectedFile.writeText(frameworkTypeNames(headerProvider.get().readText()).joinToString("\n", postfix = "\n"))
    }
  }
}

abstract class CheckUmbrellaFrameworkTypesTask : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val headerFile: RegularFileProperty

  @get:InputFile
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val expectedFile: RegularFileProperty

  @get:OutputFile
  abstract val marker: RegularFileProperty

  @TaskAction
  fun check() {
    val actual = frameworkTypeNames(headerFile.get().asFile.readText())
    val file = expectedFile.get().asFile
    val expected = file.readLines().filter { it.isNotBlank() }
    if (actual != expected) {
      val added = actual - expected.toSet()
      val removed = expected - actual.toSet()
      throw GradleException(
        "The iOS framework exports different Objective-C types than ${file.name} lists. A type reaches Swift when an " +
          "exported module's public API references it, so check that each added type is meant for Swift (hide the " +
          "rest with @HiddenFromObjC), then run `./gradlew :umbrella:updateUmbrellaFrameworkTypes` and commit the " +
          "file.\nAdded: $added\nRemoved: $removed",
      )
    }
    marker.get().asFile.writeText("OK\n")
  }
}
