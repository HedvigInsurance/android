import Authlib
import Foundation
import KMPNativeCoroutinesAsync

/// Three `AuthenticationClientAuthLib` calls written against the Swift export API. Compile-only: nothing here runs in
/// the tests, since every call would reach the auth service.
public final class AuthClientSketch {
    private let repository: NetworkAuthRepository

    public init() {
        repository = NetworkAuthRepository(environment: .STAGING, additionalHttpHeadersProvider: { [:] })
    }

    /// `submit(otpState:)`: a plain `try await`, then a downcast to the concrete result, as today.
    public func submit(verifyUrl: String, code: String) async throws -> String {
        let result = try await repository.submitOtp(verifyUrl: verifyUrl, otp: code)
        if let success = result as? SubmitOtpResult.Success {
            return success.loginAuthorizationCode.code
        }
        throw URLError(.badServerResponse)
    }

    /// The same call unchanged from Ugglan, through KMP-NativeCoroutines' compatibility overload.
    public func submitUnchanged(verifyUrl: String, code: String) async throws -> String {
        let data = try await asyncFunction(for: repository.submitOtp(verifyUrl: verifyUrl, otp: code))
        if let data = data as? SubmitOtpResult.Success {
            return data.loginAuthorizationCode.code
        }
        throw URLError(.badServerResponse)
    }

    /// `startSeBankId`: an exhaustive switch over the sealed result, then the status flow as an AsyncSequence.
    public func startSeBankId(update: (String) -> Void) async throws {
        let attempt = try await repository.startLoginAttempt(
            loginMethod: .SE_BANKID,
            market: .SE,
            personalNumber: nil,
            email: nil
        )
        switch attempt.sealedType() {
        case .bankIdProperties(let properties):
            update(properties.value.autoStartToken)
            for try await status in repository.observeLoginStatus(statusUrl: properties.value.statusUrl).asAsyncSequence() {
                switch status.sealedType() {
                case .pending(let pending): update(pending.value.statusMessage)
                case .completed(let completed): update(completed.value.authorizationCode.code); return
                case .failed(let failed): throw MemberFacingError(message: failed.value.localisedMessage)
                case .exception: throw URLError(.unknown)
                }
            }
        case .error(let error):
            switch error {
            case .localised(let localised): throw MemberFacingError(message: localised.value.reason)
            case .backendErrorResponse, .iOError, .serverError, .unknownError: throw URLError(.badServerResponse)
            }
        case .otpProperties:
            break
        }
    }
}
