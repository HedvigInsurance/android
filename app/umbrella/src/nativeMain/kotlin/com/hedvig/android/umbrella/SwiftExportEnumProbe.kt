@file:OptIn(ExperimentalObjCName::class, ExperimentalObjCEnum::class)

package com.hedvig.android.umbrella

import kotlin.experimental.ExperimentalObjCEnum
import kotlin.experimental.ExperimentalObjCName
import kotlin.native.ObjCEnum
import kotlin.native.ObjCName

// SPIKE ONLY: each enum tries one way of renaming Swift export enum cases or types.

/** Attempt 1: `@ObjCName(swiftName = ...)` on an entry. */
enum class ProbeEntrySwiftName {
  @ObjCName(swiftName = "svSe")
  SV_SE,
  EN_SE,
}

/** Attempt 2: `@ObjCName(name)` on an entry. */
enum class ProbeEntryName {
  @ObjCName("svSe")
  SV_SE,
  EN_SE,
}

/** Attempt 3: `@ObjCName(swiftName = ...)` on the enum class. */
@ObjCName(swiftName = "ProbeRenamed")
enum class ProbeClassSwiftName {
  SV_SE,
  EN_SE,
}

/** Attempt 4: `@ObjCEnum` on the class and `@ObjCEnum.EntryName` on an entry. */
@ObjCEnum("ProbeObjCEnum", swiftName = "ProbeObjCEnumSwift")
enum class ProbeObjCEnum {
  @ObjCEnum.EntryName("svSe", swiftName = "svSe")
  SV_SE,
  EN_SE,
}

/** Attempt 5: `@ObjCName` with both names on an entry. */
enum class ProbeEntryBothNames {
  @ObjCName(name = "svSe", swiftName = "svSe")
  SV_SE,
  EN_SE,
}

/** Attempt 6: `@ObjCEnum` on the class only, no entry annotation. */
@ObjCEnum
enum class ProbeObjCEnumBare {
  SV_SE,
  EN_SE,
}

/** Attempt 7: camelCase entries in Kotlin itself. */
enum class ProbeCamelCase {
  svSe,
  enSe,
}

/** Attempt 8: a camelCase alias on the companion. */
enum class ProbeCompanionAlias {
  SV_SE,
  EN_SE,
  ;

  companion object {
    val svSe: ProbeCompanionAlias get() = SV_SE
  }
}
