package com.hedvig.android.authlib

import com.rickclephas.kmp.nativecoroutines.NativeCoroutines
import kotlinx.coroutines.flow.Flow

public interface AuthRepository {
  @NativeCoroutines
  public suspend fun startLoginAttempt(
    loginMethod: LoginMethod,
    market: OtpMarket,
    personalNumber: String? = null,
    email: String? = null,
  ): AuthAttemptResult

  /**
   * Returns a sequence of [LoginStatusResult] for as long as the status is still [LoginStatusResult.Pending].
   * Continuously queries the status every [POLL_DELAY_MILLIS] milliseconds while the sequence is still active.
   * When the last [LoginStatusResult] response which is not [LoginStatusResult.Pending] is sent, the sequence ends
   * successfully.
   */
  @NativeCoroutines
  public fun observeLoginStatus(statusUrl: StatusUrl): Flow<LoginStatusResult>

  @NativeCoroutines
  public suspend fun submitOtp(verifyUrl: String, otp: String): SubmitOtpResult

  @NativeCoroutines
  public suspend fun resendOtp(resendUrl: String): ResendOtpResult

  @NativeCoroutines
  public suspend fun exchange(grant: Grant): AuthTokenResult

  @NativeCoroutines
  public suspend fun revoke(token: String): RevokeResult
}

public enum class LoginMethod {
  SE_BANKID,
  OTP,
}

public enum class OtpMarket {
  SE,
  NO,
  DK,
}

public sealed interface AuthAttemptResult {
  public sealed interface Error : AuthAttemptResult {
    public data class Localised(val reason: String) : Error

    public data class BackendErrorResponse(val message: String) : Error

    public data class IOError(val message: String, val throwable: Throwable? = null) : Error

    /**
     * The auth service answered with a 5xx. Its body is the framework's default error page rather than a typed
     * response, so [statusCode] is all the caller gets to act on.
     */
    public data class ServerError(val statusCode: Int) : Error

    public data class UnknownError(val message: String) : Error
  }

  public data class BankIdProperties(
    val id: String,
    val statusUrl: StatusUrl,
    val autoStartToken: String,
  ) : AuthAttemptResult

  public data class OtpProperties(
    val id: String,
    val statusUrl: StatusUrl,
    val resendUrl: String,
    val verifyUrl: String,
    val maskedEmail: String?,
  ) : AuthAttemptResult
}

public sealed interface AuthTokenResult {
  // SPIKE: was `Error`. Two nested sealed interfaces named `Error` (here and in AuthAttemptResult) both generate a
  // Swift `Error_SealedType`, which Swift export replaces with an unresolvable `removedDueToConflicts` type.
  public sealed interface TokenError : AuthTokenResult {
    public val message: String

    public data class BackendErrorResponse(override val message: String) : TokenError

    public data class IOError(override val message: String) : TokenError

    public data class UnknownError(override val message: String) : TokenError
  }

  public data class Success(
    val accessToken: AccessToken,
    val refreshToken: RefreshToken,
  ) : AuthTokenResult
}

public sealed interface LoginStatusResult {
  public data class Exception(val message: String) : LoginStatusResult

  public data class Failed(val localisedMessage: String) : LoginStatusResult

  public data class Pending(
    val statusMessage: String,
    val bankIdProperties: BankIdProperties?,
  ) : LoginStatusResult {
    public data class BankIdProperties(
      val autoStartToken: String,
      val liveQrCodeData: String,
      val bankIdAppOpened: Boolean,
    )
  }

  public data class Completed(val authorizationCode: AuthorizationCodeGrant) : LoginStatusResult
}

public sealed interface SubmitOtpResult {
  public data class Error(val message: String) : SubmitOtpResult

  public data class Success(val loginAuthorizationCode: AuthorizationCodeGrant) : SubmitOtpResult
}

public sealed interface ResendOtpResult {
  public data class Error(val message: String) : ResendOtpResult

  public data object Success : ResendOtpResult
}

public sealed interface Grant {
  public val code: String
}

public data class AuthorizationCodeGrant(override val code: String) : Grant

public data class RefreshTokenGrant(override val code: String) : Grant

public data class AccessToken(
  val token: String,
  val expiryInSeconds: Long,
)

public data class RefreshToken(
  val token: String,
  val expiryInSeconds: Long,
)

public sealed interface RevokeResult {
  public data class Error(val message: String) : RevokeResult

  public data object Success : RevokeResult
}

public data class StatusUrl(val url: String)
