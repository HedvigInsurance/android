import Foundation
import HedvigShared
import KMPNativeCoroutinesAsync
import SwiftUI

final class TokenFetcher: NSObject, AccessTokenFetcher {
    func fetch() async throws -> String? { nil }
}
final class DeviceFetcher: NSObject, DeviceIdFetcher {
    func fetch() async throws -> String? { nil }
}
final class LanguageSource: NSObject, IosLanguageSource {
    func currentLanguage() -> Language { .enSe }
}
final class Sink: NSObject, IosLogSink {
    func log(priority: LogPriority, tag: String?, message: String) { print(message) }
}

nonisolated
func useKotlin() async -> String {
    IosLogcatLogger.companion.install(sink: Sink(), minimumPriority: .info)
    let holder = IosGraphHolderKt.createIosGraphHolder(
        appFlavor: .staging,
        accessTokenFetcher: TokenFetcher(),
        deviceIdFetcher: DeviceFetcher(),
        languageSource: LanguageSource(),
        networkLogPolicy: NetworkLogPolicy(logsHttpBodies: false, logsGraphqlData: false, logsGraphqlErrors: true)
    )
    let repository = NetworkAuthRepository(environment: .staging, additionalHttpHeadersProvider: { [:] })
    do {
        let messages = try await asyncFunction(for: holder.publicImportantMessagesService().messages())
        let attempt = try await asyncFunction(for: repository.startLoginAttempt(loginMethod: .otp, market: .se, personalNumber: nil, email: "a@b.c"))
        return "\(messages.count) \(attempt)"
    } catch {
        return "\(error)"
    }
}

@main
struct SpikeApp: App {
    @State private var text = "objc"
    var body: some Scene { WindowGroup { Text(text).task { text = await useKotlin() } } }
}
