package com.hedvig.android.konsist

import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

class NamingTest {
  private val classes by lazy { appProductionScope.classes(includeNested = true) }

  @Test
  fun `ViewModels end with ViewModel`() {
    classes
      .filter { declaration ->
        declaration.annotations.any { it.name == "HedvigViewModel" } ||
          declaration.parents(true).any { it.simpleName == "MoleculeViewModel" }
      }
      .assertTrue(strict = true) { it.name.endsWith("ViewModel") }
  }

  @Test
  fun `Presenters end with Presenter`() {
    classes
      .filter { declaration -> declaration.parents(true).any { it.simpleName == "MoleculePresenter" } }
      .assertTrue(strict = true) { it.name.endsWith("Presenter") }
  }

  @Test
  fun `use case implementations are named after a use case`() {
    classes
      .filter { declaration -> declaration.parents().any { it.simpleName.endsWith("UseCase") } }
      .assertTrue(strict = true) { it.name.contains("UseCase") }
  }

  @Test
  fun `entry functions end with Entries`() {
    appProductionScope.functions(includeNested = false, includeLocal = false)
      .filter { it.receiverType?.text?.startsWith("EntryProviderScope") == true && it.name != "hedvigEntryProvider" }
      .assertTrue(strict = true) { it.name.endsWith("Entries") }
  }
}
