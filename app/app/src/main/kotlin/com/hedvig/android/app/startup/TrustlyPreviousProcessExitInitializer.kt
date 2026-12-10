package com.hedvig.android.app.startup

import android.content.Context
import androidx.startup.Initializer
import com.hedvig.android.feature.connect.payment.trustly.sdk.TrustlyPreviousProcessExit

/** After Datadog, so the line about the previous process reaches the Datadog logger. */
@Suppress("unused") // Used in /app/src/main/AndroidManifest.xml
class TrustlyPreviousProcessExitInitializer : Initializer<Unit> {
  override fun create(context: Context) {
    TrustlyPreviousProcessExit.install(context)
  }

  override fun dependencies(): List<Class<out Initializer<*>>> {
    return listOf(DatadogInitializerImpl::class.java)
  }
}
