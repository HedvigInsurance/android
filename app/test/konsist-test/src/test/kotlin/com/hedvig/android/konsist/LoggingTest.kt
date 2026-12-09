package com.hedvig.android.konsist

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

/** All logging goes through `logcat` from `:logging-public`; Timber is only the set of trees behind it. */
class LoggingTest {
  @Test
  fun `only logging setup uses Timber or android util Log`() {
    shippedScope.files
      .filter { it.usesTimberOrAndroidLog() }
      .assertTrue(additionalMessage = "Log through logcat from :logging-public instead.") { it.isLoggingSetup() }
  }

  @Test
  fun `shipped code does not print to the console`() {
    shippedScope.files.assertFalse(additionalMessage = "Log through logcat from :logging-public instead.") {
      consoleOutput.containsMatchIn(it.text)
    }
  }

  private fun KoFileDeclaration.usesTimberOrAndroidLog(): Boolean = imports.any { it.name in loggingImports } ||
    loggingImports.any { text.contains("$it.") }

  /** `:logging-public` itself, a Timber tree, or the place that plants one. */
  private fun KoFileDeclaration.isLoggingSetup(): Boolean = moduleName == "app/logging/logging-public" ||
    classes(includeNested = true).any { declaration -> declaration.parents().any { it.simpleName in timberTrees } } ||
    text.contains("Timber.plant(")

  private companion object {
    val loggingImports = setOf("timber.log.Timber", "android.util.Log")
    val timberTrees = setOf("Tree", "DebugTree")
    val consoleOutput = Regex("""(?<![\w.])print(ln)?\(|\bSystem\.(out|err)\.""")
  }
}
