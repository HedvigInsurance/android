@file:OptIn(ExperimentalNativeApi::class, NativeRuntimeApi::class, ExperimentalStdlibApi::class)

package com.hedvig.android.umbrella

import com.apollographql.apollo.exception.ApolloNetworkException
import com.hedvig.android.core.common.MemberFacingErrorMessage
import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.core.datastore.DeviceIdFetcher
import com.hedvig.android.data.importantmessages.ios.PublicImportantMessageItem
import com.hedvig.android.data.importantmessages.ios.PublicImportantMessageLinkItem
import com.hedvig.android.data.importantmessages.ios.PublicImportantMessageSeverity
import com.hedvig.android.iosdata.bridge.IosGraphHolder
import com.hedvig.android.iosdata.bridge.ReadFailure
import com.hedvig.android.iosdata.bridge.ReadFailureKind
import com.hedvig.android.iosdata.bridge.component
import com.hedvig.android.iosdata.bridge.iosReadOrThrow
import com.hedvig.android.language.IosLanguageSource
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import com.hedvig.android.network.clients.AccessTokenFetcher
import com.rickclephas.kmp.nativecoroutines.NativeCoroutines
import dev.zacsweers.metro.ContributesTo
import kotlin.concurrent.AtomicInt
import kotlin.coroutines.cancellation.CancellationException
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.Cleaner
import kotlin.native.ref.createCleaner
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * SPIKE ONLY (experiment/swift-export-spike). Lets XCTest exercise errors, cancellation, the Swift-implemented inputs
 * and the returned-object leak without any network call.
 */
class SwiftExportProbe {
  /** How many [slowRead] coroutines saw a cancellation. */
  val cancelledReads: Int get() = cancelled.value

  @NativeCoroutines
  suspend fun failingRead(kind: ReadFailureKind, memberFacing: Boolean): String = iosReadOrThrow {
    when {
      memberFacing -> raise(MemberFacingErrorMessage("Text for the member"))
      kind == ReadFailureKind.NETWORK -> throw ApolloNetworkException("offline")
      else -> throw ReadFailure(kind)
    }
  }

  @NativeCoroutines
  suspend fun slowRead(): String = iosReadOrThrow {
    try {
      delay(30.seconds)
      "finished"
    } catch (e: CancellationException) {
      cancelled.incrementAndGet()
      throw e
    }
  }

  @NativeCoroutines
  fun countTo(n: Int): Flow<Int> = flow {
    for (i in 1..n) {
      emit(i)
      delay(10)
    }
  }

  /** Not annotated `@Throws`. */
  fun throwsUnannotated(): String = error("thrown from a function without @Throws")

  @Throws(IllegalStateException::class)
  fun throwsAnnotated(): String = error("thrown from a function with @Throws")

  /** An exported model per call, as a read returns. */
  fun message(index: Int): PublicImportantMessageItem = PublicImportantMessageItem(
    id = "id-$index",
    message = "message $index",
    severity = PublicImportantMessageSeverity.INFO,
    link = PublicImportantMessageLinkItem(url = "https://example.com", buttonText = "Open"),
  )

  /** A model that counts its own release, for the leak repro. */
  fun trackedModel(index: Int): TrackedModel = TrackedModel(index)

  /** Runs a full GC and returns live [TrackedModel]s. */
  fun liveTrackedModels(): Int {
    GC.collect()
    return TrackedModel.created.value - TrackedModel.released.value
  }

  /** Bytes the Kotlin heap holds after a full GC. */
  fun kotlinHeapBytes(): Long {
    GC.collect()
    return GC.lastGCInfo?.memoryUsageAfter?.values?.sumOf { it.totalObjectsSizeBytes } ?: -1L
  }

  /** Calls the inputs the iOS app passed into the graph, the way the network clients do. */
  @NativeCoroutines
  suspend fun callInputs(holder: IosGraphHolder): String {
    val inputs = holder.component<SwiftExportProbeComponent>()
    val token = inputs.accessTokenFetcher.fetch()
    val deviceId = inputs.deviceIdFetcher.fetch()
    val language = inputs.languageSource.currentLanguage()
    logcat(LogPriority.WARN, tag = "probe") { "inputs called" }
    return "token=$token device=$deviceId language=$language"
  }

  private companion object {
    val cancelled = AtomicInt(0)
  }
}

class TrackedModel(val index: Int) {
  @Suppress("unused")
  private val cleaner: Cleaner = createCleaner(released) { it.incrementAndGet() }

  init {
    created.incrementAndGet()
  }

  internal companion object {
    val created = AtomicInt(0)
    val released = AtomicInt(0)
  }
}

@ContributesTo(AppScope::class)
interface SwiftExportProbeComponent {
  val accessTokenFetcher: AccessTokenFetcher
  val deviceIdFetcher: DeviceIdFetcher
  val languageSource: IosLanguageSource
}
