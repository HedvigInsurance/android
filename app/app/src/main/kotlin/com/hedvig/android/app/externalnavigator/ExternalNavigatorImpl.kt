package com.hedvig.android.app.externalnavigator

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.LabeledIntent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import com.hedvig.android.language.Language
import com.hedvig.android.language.LanguageService
import com.hedvig.android.language.withAppLanguage
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import com.hedvig.android.navigation.activity.ExternalNavigator
import hedvig.resources.R
import hedvig.resources.Res
import hedvig.resources.TOAST_PLAY_STORE_MISSING_ON_DEVICE
import hedvig.resources.login_bottom_sheet_view_code
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString

internal class ExternalNavigatorImpl(
  private val activity: Activity,
  private val buildConfigApplicationId: String,
  private val languageService: LanguageService,
) : ExternalNavigator {
  override fun openAppSettings() {
    val permissionActivity = Intent(
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      "package:$buildConfigApplicationId".toUri(),
    )
    if (activity.packageManager.resolveActivity(permissionActivity, 0) != null) {
      activity.startActivity(permissionActivity)
      return
    }
    activity.startActivity(Intent(Intent(Settings.ACTION_SETTINGS)))
  }

  override fun tryOpenPlayStore() {
    activity.tryOpenPlayStore(languageService.getLanguage())
  }

  override fun tryToDialPhone(number: String) {
    try {
      activity.startActivity(
        Intent(
          Intent.ACTION_DIAL,
          "tel:$number".toUri(),
        ),
      )
    } catch (exception: Throwable) {
      logcat(LogPriority.ERROR, exception) {
        "Could not open dial activity in deflect emergency destination"
      }
    }
  }

  /**
   * Currently opens a selection sheet with the title "Select code" always.
   * Todo look for a way to just open the default email app without having to also start a draft email in the process
   */
  override fun openEmailApp() {
    activity.openEmail(
      activity.withAppLanguage(languageService.getLanguage()).getString(R.string.login_bottom_sheet_view_code),
    )
  }

  override fun openGlassShowcase() {
    // Named by string: the activity's module is only on the debug and staging classpaths.
    val intent = Intent().setClassName(activity, "com.hedvig.android.feature.glass.showcase.GlassShowcaseActivity")
    if (activity.packageManager.resolveActivity(intent, 0) == null) {
      logcat(LogPriority.WARN) { "The glass showcase is not part of this build" }
      return
    }
    activity.startActivity(intent)
  }
}

private fun Context.tryOpenPlayStore(language: Language) {
  if (canOpenPlayStore()) {
    openPlayStore()
  } else {
    Toast.makeText(
      this,
      withAppLanguage(language).getString(R.string.TOAST_PLAY_STORE_MISSING_ON_DEVICE),
      Toast.LENGTH_LONG,
    ).show()
  }
}

@SuppressLint("QueryPermissionsNeeded")
private fun Context.canOpenPlayStore() = playStoreIntent().resolveActivity(packageManager) != null

private fun Context.playStoreIntent() = Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri())

private fun Context.openPlayStore() {
  val intent = Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri())
  intent.flags = (
    Intent.FLAG_ACTIVITY_NO_HISTORY
      or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
      or Intent.FLAG_ACTIVITY_NEW_DOCUMENT
  )
  startActivity(intent)
}

private fun Activity.openEmail(title: String) {
  val emailIntent = Intent(Intent.ACTION_VIEW, "mailto:".toUri())

  val resInfo = packageManager.queryIntentActivities(emailIntent, 0)
  if (resInfo.isNotEmpty()) {
    // First create an intent with only the package name of the first registered email app
    // and build a picked based on it
    val intentChooser = packageManager.getLaunchIntentForPackage(
      resInfo.first().activityInfo.packageName,
    )
    val openInChooser = Intent.createChooser(intentChooser, title)

    try {
      // Then create a list of LabeledIntent for the rest of the registered email apps and add to the picker selection
      val emailApps = resInfo.toLabeledIntentArray(packageManager)
      openInChooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, emailApps)
    } catch (_: NullPointerException) {
      // OnePlus crash prevention. Simply go with the initial email app found, don't give more options.
      // console.firebase.google.com/u/0/project/hedvig-app/crashlytics/app/android:com.hedvig.app/issues/06823149a4ff8a411f4508e0cbfae9f4
    }

    startActivity(openInChooser)
  } else {
    logcat(LogPriority.ERROR) { "No email app found" }
  }
}

private fun List<ResolveInfo>.toLabeledIntentArray(packageManager: PackageManager): Array<LabeledIntent> = map {
  val packageName = it.activityInfo.packageName
  val intent = packageManager.getLaunchIntentForPackage(packageName)
  LabeledIntent(intent, packageName, it.loadLabel(packageManager), it.icon)
}.toTypedArray()
