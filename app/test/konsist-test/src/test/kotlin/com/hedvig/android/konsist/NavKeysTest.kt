package com.hedvig.android.konsist

import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

/** The back stack is serialized into saved state, so every concrete destination key must be serializable. */
class NavKeysTest {
  private val keys by lazy {
    appProductionScope.classesAndObjects(includeNested = true, includeLocal = false)
      .filterNot { it is KoClassDeclaration && (it.hasAbstractModifier || it.hasSealedModifier) }
      .filter { declaration -> declaration.parents(true).any { it.simpleName == "HedvigNavKey" } }
  }

  @Test
  fun `navigation keys are Serializable`() {
    keys.assertTrue(strict = true) { key -> key.annotations.any { it.name == "Serializable" } }
  }

  @Test
  fun `navigation keys end with Key`() {
    keys.assertTrue(strict = true) { it.name.endsWith("Key") }
  }
}
