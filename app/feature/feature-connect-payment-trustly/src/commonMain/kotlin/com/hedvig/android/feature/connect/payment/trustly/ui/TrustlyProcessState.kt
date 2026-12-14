package com.hedvig.android.feature.connect.payment.trustly.ui

import kotlin.random.Random

/**
 * The state of the open checkout, kept on disk while it is open, so that the next process can tell a checkout ended
 * by the system killing the app from one the member left. Times are elapsed durations at the moment the state is
 * published, turned into epoch times when encoded.
 */
internal class TrustlyProcessState(
  val orderId: String?,
  val inBackground: Boolean,
  val msSinceBackground: Long?,
  val redirects: Int,
  val msSinceRedirect: Long?,
  val step: Int,
)

/** The state read back from disk, with epoch times and the process that wrote it. */
internal data class DecodedTrustlyProcessState(
  val processToken: String,
  val lastWriteEpochMs: Long,
  val orderId: String?,
  val inBackground: Boolean,
  val backgroundAtEpochMs: Long?,
  val redirects: Int,
  val redirectAtEpochMs: Long?,
  val step: Int,
)

/**
 * `v1;<process token>;<write epoch ms>;<orderId or ->;<0 or 1 in background>;<background epoch ms or ->;<redirects>;
 * <last redirect epoch ms or ->;<step>`.
 */
internal fun encodeTrustlyProcessState(state: TrustlyProcessState, processToken: String, nowEpochMs: Long): String {
  val orderId = state.orderId?.takeIf { SAFE_ORDER_ID.matches(it) }
  return listOf(
    PROCESS_STATE_VERSION,
    processToken,
    nowEpochMs.toString(),
    orderId ?: NONE,
    if (state.inBackground) "1" else "0",
    state.msSinceBackground?.let { (nowEpochMs - it).toString() } ?: NONE,
    state.redirects.coerceAtLeast(0).toString(),
    state.msSinceRedirect?.let { (nowEpochMs - it).toString() } ?: NONE,
    state.step.coerceAtLeast(0).toString(),
  ).joinToString(";")
}

/** Null for anything that is not a state written by [encodeTrustlyProcessState], so other data never logs. */
internal fun decodeTrustlyProcessState(text: String?): DecodedTrustlyProcessState? {
  if (text == null || text.isEmpty() || text.length > MAX_PROCESS_STATE_LENGTH) return null
  val parts = text.split(';')
  if (parts.size != 9 || parts[0] != PROCESS_STATE_VERSION) return null
  val processToken = parts[1].takeIf { PROCESS_TOKEN.matches(it) } ?: return null
  val lastWrite = parts[2].epochOrNone()?.value ?: return null
  val orderId = parts[3].takeIf { it != NONE }
  if (orderId != null && !SAFE_ORDER_ID.matches(orderId)) return null
  val inBackground = when (parts[4]) {
    "1" -> true
    "0" -> false
    else -> return null
  }
  val backgroundAt = parts[5].epochOrNone() ?: return null
  val redirects = parts[6].toIntOrNull()?.takeIf { it >= 0 } ?: return null
  val redirectAt = parts[7].epochOrNone() ?: return null
  val step = parts[8].toIntOrNull()?.takeIf { it >= 0 } ?: return null
  return DecodedTrustlyProcessState(
    processToken = processToken,
    lastWriteEpochMs = lastWrite,
    orderId = orderId,
    inBackground = inBackground,
    backgroundAtEpochMs = backgroundAt.value,
    redirects = redirects,
    redirectAtEpochMs = redirectAt.value,
    step = step,
  )
}

/** A token for this process, stored with the state so a state this process wrote is never read as a previous one. */
internal fun newTrustlyProcessToken(): String = buildString {
  repeat(PROCESS_TOKEN_LENGTH) { append(PROCESS_TOKEN_ALPHABET[Random.nextInt(PROCESS_TOKEN_ALPHABET.length)]) }
}

/** What the system recorded about how a previous process ended. */
internal class TrustlyProcessExit(
  val processName: String?,
  val reason: Int,
  val importance: Int,
  val status: Int,
  val timestampEpochMs: Long,
  val rssKb: Long,
  val pssKb: Long,
  val description: String?,
)

/**
 * The line for a previous process that ended with a checkout open, or null when [stored] is not a state left by
 * another process, so an ordinary app start logs nothing. The exit is the most recent one of [mainProcessName] in
 * [exits] (most recent first, as the system returns them), used only when it is not older than the state's last
 * write. Without one the line still goes out, with `reason=unknown`.
 */
internal fun trustlyPreviousProcessExitLine(
  stored: String?,
  currentProcessToken: String,
  exits: List<TrustlyProcessExit>,
  mainProcessName: String,
  lowMemoryKillReportSupported: Boolean?,
  nowEpochMs: Long,
): String? {
  val state = decodeTrustlyProcessState(stored) ?: return null
  if (state.processToken == currentProcessToken) return null
  val exit = exits.firstOrNull { it.processName == mainProcessName }?.takeIf {
    it.timestampEpochMs >= state.lastWriteEpochMs
  }
  return trustlyCheckoutLogLine(
    "previous_process_exit",
    "orderId" to state.orderId,
    "reason" to (exit?.let { exitReasonName(it.reason) } ?: "unknown"),
    "importance" to exit?.let { importanceName(it.importance) },
    "status" to exit?.status,
    "inBackground" to state.inBackground,
    "secondsInBackgroundAtExit" to
      state.backgroundAtEpochMs?.let { bg -> exit?.let { (it.timestampEpochMs - bg) / 1000 } },
    "secondsSinceRedirectAtExit" to state.redirectAtEpochMs?.let { r ->
      exit?.let { (it.timestampEpochMs - r) / 1000 }
    },
    "redirects" to state.redirects,
    "step" to state.step,
    "rssKb" to exit?.rssKb,
    "pssKb" to exit?.pssKb,
    "lowMemoryReportSupported" to lowMemoryKillReportSupported,
    "secondsSinceExit" to exit?.let { (nowEpochMs - it.timestampEpochMs) / 1000 },
    "secondsSinceLastWrite" to (nowEpochMs - state.lastWriteEpochMs) / 1000,
    "description" to exit?.description?.let { sanitisedQuoted(it, MAX_DESCRIPTION_LENGTH) },
  )
}

/** Where the checkout state is kept. Called only from the store's serial runner. */
internal interface TrustlyProcessStateStorage {
  fun read(): String?

  fun write(state: String)

  fun clear()
}

/**
 * Keeps the open checkout's state in [storage] and reports the previous process's. Every read and write goes through
 * [runSerially], one task at a time and in order, and [start] queues its read before anything else, so a checkout
 * restored at app start cannot overwrite the previous process's state before it is read.
 */
internal class TrustlyProcessStateStore(
  private val storage: TrustlyProcessStateStorage,
  private val processToken: String,
  private val nowEpochMs: () -> Long,
  private val runSerially: (() -> Unit) -> Unit,
) {
  fun start(previousLine: (stored: String?, processToken: String) -> String?, log: (String) -> Unit) {
    runSerially {
      val stored = storage.read() ?: return@runSerially
      val line = previousLine(stored, processToken)
      if (decodeTrustlyProcessState(stored)?.processToken != processToken) storage.clear()
      if (line != null) log(line)
    }
  }

  fun publish(state: TrustlyProcessState) {
    val encoded = encodeTrustlyProcessState(state, processToken, nowEpochMs())
    runSerially { storage.write(encoded) }
  }

  fun clear() {
    runSerially { storage.clear() }
  }
}

/** The names of `ApplicationExitInfo.REASON_*`. */
internal fun exitReasonName(reason: Int): String = when (reason) {
  0 -> "UNKNOWN"
  1 -> "EXIT_SELF"
  2 -> "SIGNALED"
  3 -> "LOW_MEMORY"
  4 -> "CRASH"
  5 -> "CRASH_NATIVE"
  6 -> "ANR"
  7 -> "INITIALIZATION_FAILURE"
  8 -> "PERMISSION_CHANGE"
  9 -> "EXCESSIVE_RESOURCE_USAGE"
  10 -> "USER_REQUESTED"
  11 -> "USER_STOPPED"
  12 -> "DEPENDENCY_DIED"
  13 -> "OTHER"
  14 -> "FREEZER"
  15 -> "PACKAGE_STATE_CHANGE"
  16 -> "PACKAGE_UPDATED"
  else -> "REASON_$reason"
}

/** The names of `ActivityManager.RunningAppProcessInfo.IMPORTANCE_*`. */
internal fun importanceName(importance: Int): String = when (importance) {
  100 -> "FOREGROUND"
  125 -> "FOREGROUND_SERVICE"
  130 -> "PERCEPTIBLE_PRE_26"
  150 -> "TOP_SLEEPING_PRE_28"
  170 -> "CANT_SAVE_STATE_PRE_26"
  200 -> "VISIBLE"
  230 -> "PERCEPTIBLE"
  300 -> "SERVICE"
  325 -> "TOP_SLEEPING"
  350 -> "CANT_SAVE_STATE"
  400 -> "CACHED"
  500 -> "EMPTY"
  1000 -> "GONE"
  else -> "IMPORTANCE_$importance"
}

private const val MAX_PROCESS_STATE_LENGTH = 256

private class Epoch(val value: Long?)

private fun String.epochOrNone(): Epoch? = when {
  this == NONE -> Epoch(null)
  else -> toLongOrNull()?.takeIf { it > 0 }?.let { Epoch(it) }
}

private const val PROCESS_STATE_VERSION = "v1"
private const val NONE = "-"
private val SAFE_ORDER_ID = Regex("[A-Za-z0-9]{1,64}")
private const val PROCESS_TOKEN_LENGTH = 16
private const val PROCESS_TOKEN_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
private val PROCESS_TOKEN = Regex("[a-z0-9]{1,32}")
