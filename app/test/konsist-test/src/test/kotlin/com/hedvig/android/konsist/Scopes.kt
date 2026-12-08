package com.hedvig.android.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoParentDeclaration

/** Every source set of every module under `app/`, tests included. Parsed once for the whole test JVM. */
internal val appScope: KoScope by lazy {
  Konsist.scopeFromProject().slice { it.moduleName.startsWith("app/") }
}

/** The non-test source sets of every module under `app/`, test-support modules (`logging-test`, `auth-event-fake`) included. */
internal val appProductionScope: KoScope by lazy {
  Konsist.scopeFromProduction().slice { it.moduleName.startsWith("app/") }
}

/** [appProductionScope] without the test-support modules, which only test source sets depend on. */
internal val shippedScope: KoScope by lazy {
  appProductionScope.slice { !it.isInTestSupportModule() }
}

private fun KoFileDeclaration.isInTestSupportModule(): Boolean {
  val module = moduleName.substringAfterLast('/')
  return module.endsWith("-test") || module.endsWith("-fake") || module.startsWith("test-")
}

/** The parent's name without its package qualifier, type arguments or constructor call. */
internal val KoParentDeclaration.simpleName: String
  get() = name.substringBefore('<').substringBefore('(').substringAfterLast('.').trim()
