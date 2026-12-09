package com.hedvig.android.konsist

import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

/**
 * A `DemoSwitcher` subclass is the single app-wide binding of its type. The prod and demo implementations it wraps
 * are injected by their concrete class, so binding either of them too is a duplicate binding.
 */
class DemoSwitcherTest {
  private val switchers by lazy {
    appProductionScope.classes(includeNested = true).filter { it.parents().any { p -> p.simpleName == "DemoSwitcher" } }
  }

  @Test
  fun `demo switchers are app-wide singletons carrying the binding`() {
    switchers.assertTrue(strict = true) { switcher ->
      switcher.name.startsWith("Switching") &&
        switcher.annotations.any { it.name == "SingleIn" && it.text.contains("AppScope") } &&
        switcher.annotations.any { it.name == "ContributesBinding" && it.text.contains("AppScope") }
    }
  }

  @Test
  fun `implementations wrapped by a demo switcher are not bound themselves`() {
    val wrapped = switchers
      .flatMap { it.primaryConstructor?.parameters.orEmpty() }
      .filter { it.name == "prodImpl" || it.name == "demoImpl" }
      .map { it.type.text.removeSuffix("?") }
      .toSet()
    appProductionScope.classes(includeNested = true)
      .filter { it.name in wrapped }
      .assertFalse(strict = true) { implementation ->
        implementation.annotations.any { it.name.startsWith("Contributes") }
      }
  }
}
