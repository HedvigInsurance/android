package com.hedvig.android.konsist

import com.lemonappdev.konsist.api.verify.assertFalse
import org.junit.Test

/** Imports must leave the meaning-carrying receiver at the call site: `Res.string.FOO`, `Clock.System.now()`. */
class ImportsTest {
  @Test
  fun `resource accessors are not imported through Res`() {
    appScope.files.flatMap { it.imports }.assertFalse(
      additionalMessage = "Import `Res` and write `Res.string.FOO` / `Res.drawable.x` at the call site.",
    ) {
      resourceAccessor.containsMatchIn(it.name)
    }
  }

  @Test
  fun `Clock System is not imported`() {
    appScope.files.flatMap { it.imports }.assertFalse(
      additionalMessage = "Write `Clock.System.now()`: a bare `System.now()` reads as java.lang.System.",
    ) {
      it.name.endsWith("Clock.System")
    }
  }

  private companion object {
    val resourceAccessor = Regex("""(^|\.)Res\.[a-z]\w*$""")
  }
}
