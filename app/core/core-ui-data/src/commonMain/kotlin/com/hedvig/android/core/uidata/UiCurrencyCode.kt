@file:OptIn(ExperimentalObjCEnum::class, ExperimentalObjCName::class, ExperimentalObjCRefinement::class)

package com.hedvig.android.core.uidata

import kotlin.experimental.ExperimentalObjCEnum
import kotlin.experimental.ExperimentalObjCName
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC
import kotlin.native.ObjCEnum
import kotlin.native.ObjCName
import kotlinx.serialization.Serializable
import octopus.type.CurrencyCode

/** Reaches Swift as the enum `UiCurrencyCode`. */
@ObjCName(name = "HedvigSharedUiCurrencyCode", swiftName = "UiCurrencyCode", exact = true)
@ObjCEnum
@Serializable
enum class UiCurrencyCode {
  SEK,
  DKK,
  NOK,
  ;

  @HiddenFromObjC
  companion object {
    fun fromCurrencyCode(currencyCode: CurrencyCode): UiCurrencyCode {
      return when (currencyCode) {
        CurrencyCode.SEK -> SEK
        CurrencyCode.DKK -> DKK
        CurrencyCode.NOK -> NOK
        CurrencyCode.UNKNOWN__ -> error("Unknown currency code")
      }
    }
  }
}

internal fun CurrencyCode.toUiCurrencyCode(): UiCurrencyCode {
  return UiCurrencyCode.fromCurrencyCode(this)
}
