package com.hedvig.android.navigation.activity

interface ExternalNavigator {
  fun openAppSettings()

  fun tryOpenPlayStore()

  fun tryToDialPhone(number: String)

  fun openEmailApp()

  /** Opens the glass effects showcase, which only debug and staging Android builds contain. */
  fun openGlassShowcase()
}
