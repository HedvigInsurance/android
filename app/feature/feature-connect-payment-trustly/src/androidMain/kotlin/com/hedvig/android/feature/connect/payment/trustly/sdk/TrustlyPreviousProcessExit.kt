package com.hedvig.android.feature.connect.payment.trustly.sdk

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.getSystemService
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyCheckoutDiagnostics
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyProcessExit
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyProcessStateStorage
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyProcessStateStore
import com.hedvig.android.feature.connect.payment.trustly.ui.newTrustlyProcessToken
import com.hedvig.android.feature.connect.payment.trustly.ui.trustlyPreviousProcessExitLine
import com.hedvig.android.logger.logcat
import java.util.concurrent.Executors

/**
 * Keeps the open Trustly checkout's state in a private preferences file, and logs once, at start, how the previous
 * process ended when it left a checkout open: a checkout that stops after `background` is then either the system
 * killing the app or a member who gave up. All disk work runs on one background thread.
 */
object TrustlyPreviousProcessExit {
  /** Call once per process start, after logging is set up. Never throws. */
  fun install(context: Context) {
    runCatching {
      val appContext = context.applicationContext ?: context
      val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "TrustlyPreviousProcessExit").apply { isDaemon = true }
      }
      val store = TrustlyProcessStateStore(
        storage = PreferencesStorage(appContext),
        processToken = newTrustlyProcessToken(),
        nowEpochMs = System::currentTimeMillis,
        runSerially = { task -> runCatching { executor.execute { runCatching(task) } } },
      )
      store.start(
        previousLine = { stored, processToken ->
          trustlyPreviousProcessExitLine(
            stored = stored,
            currentProcessToken = processToken,
            exits = previousExits(appContext),
            mainProcessName = appContext.packageName,
            lowMemoryKillReportSupported = lowMemoryKillReportSupported(),
            nowEpochMs = System.currentTimeMillis(),
          )
        },
        log = { line -> logcat { line } },
      )
      TrustlyCheckoutDiagnostics.processStateSink = { state ->
        if (state == null) store.clear() else store.publish(state)
      }
    }
  }

  private fun previousExits(context: Context): List<TrustlyProcessExit> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
    return runCatching { exitsSinceR(context) }.getOrDefault(emptyList())
  }

  @RequiresApi(Build.VERSION_CODES.R)
  private fun exitsSinceR(context: Context): List<TrustlyProcessExit> {
    val activityManager = context.getSystemService<ActivityManager>() ?: return emptyList()
    return activityManager.getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXIT_RECORDS).map { info ->
      TrustlyProcessExit(
        processName = info.processName,
        reason = info.reason,
        importance = info.importance,
        status = info.status,
        timestampEpochMs = info.timestamp,
        rssKb = info.rss,
        pssKb = info.pss,
        description = info.description,
      )
    }
  }

  private fun lowMemoryKillReportSupported(): Boolean? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    return runCatching { ActivityManager.isLowMemoryKillReportSupported() }.getOrNull()
  }
}

private class PreferencesStorage(private val context: Context) : TrustlyProcessStateStorage {
  private val preferences: SharedPreferences by lazy {
    context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
  }

  override fun read(): String? = preferences.getString(KEY_STATE, null)

  override fun write(state: String) {
    preferences.edit().putString(KEY_STATE, state).commit()
  }

  override fun clear() {
    preferences.edit().remove(KEY_STATE).commit()
  }
}

private const val PREFERENCES_NAME = "trustly_checkout_process_state"
private const val KEY_STATE = "state"
private const val MAX_EXIT_RECORDS = 16
