import Authlib
import DataImportantMessages
import Foundation
import HedvigShared
import IosDataBridge
import KotlinRuntime
import LoggingPublic
import SwiftUI

final class TokenFetcher: KotlinBase, com.hedvig.android.network.clients.AccessTokenFetcher, @unchecked Sendable {
    func fetch() async throws -> String? { nil }
}
final class DeviceFetcher: KotlinBase, com.hedvig.android.core.datastore.DeviceIdFetcher, @unchecked Sendable {
    func fetch() async throws -> String? { nil }
}
final class LanguageSource: KotlinBase, com.hedvig.android.language.IosLanguageSource, @unchecked Sendable {
    func currentLanguage() -> com.hedvig.android.language.Language { .EN_SE }
}
final class Sink: KotlinBase, IosLogSink, @unchecked Sendable {
    func log(priority: LogPriority, tag: String?, message: String) { print(message) }
}

nonisolated
func useKotlin() async -> String {
    IosLogcatLogger.Companion.shared.install(sink: Sink(), minimumPriority: .INFO)
    let holder = HedvigShared.createIosGraphHolder(
        appFlavor: .Staging,
        accessTokenFetcher: TokenFetcher(),
        deviceIdFetcher: DeviceFetcher(),
        languageSource: LanguageSource(),
        networkLogPolicy: .init(logsHttpBodies: false, logsGraphqlData: false, logsGraphqlErrors: true)
    )
    let repository = NetworkAuthRepository(environment: .STAGING, additionalHttpHeadersProvider: { [:] })
    do {
        let messages = try await holder.publicImportantMessagesService().messages()
        let attempt = try await repository.startLoginAttempt(loginMethod: .OTP, market: .SE, personalNumber: nil, email: "a@b.c")
        return "\(messages.count) \(attempt)"
    } catch {
        return "\(error)"
    }
}

@main
struct SpikeApp: App {
    @State private var text = "se"
    var body: some Scene { WindowGroup { Text(text).task { text = await useKotlin() } } }
}
