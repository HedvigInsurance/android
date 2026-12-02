package com.hedvig.android.feature.insurances.insurancedetail

import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat

/**
 * The tabs of the contract detail screen, in pager order. [deepLinkValue] is the `destination` query parameter of the
 * contract deep link, shared with the iOS app.
 */
internal enum class ContractDetailTab(val deepLinkValue: String) {
  Overview("overview"),
  Coverage("coverage"),
  Documents("documents"),
  ;

  companion object {
    /** A missing, empty or unknown value opens [Overview], so a contract link never fails over its tab. */
    fun fromDeepLinkValue(value: String?): ContractDetailTab {
      if (value.isNullOrBlank()) return Overview
      return entries.firstOrNull { it.deepLinkValue.equals(value.trim(), ignoreCase = true) }
        ?: Overview.also {
          logcat(LogPriority.WARN) { "Unknown contract detail deep link destination: $value, opening Overview" }
        }
    }
  }
}
