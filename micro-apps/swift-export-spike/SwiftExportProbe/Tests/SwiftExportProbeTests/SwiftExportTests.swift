import Authlib
import DataImportantMessages
import Foundation
import HedvigShared
import IosDataBridge
import KMPNativeCoroutinesAsync
import KotlinRuntime
import LoggingPublic
import SwiftExportProbe
import XCTest

// The four interfaces Ugglan implements, as Swift export wants them: subclasses of KotlinBase.
final class FakeAccessTokenFetcher: KotlinBase, com.hedvig.android.network.clients.AccessTokenFetcher, @unchecked Sendable {
    func fetch() async throws -> String? {
        try await Task.sleep(for: .milliseconds(10))
        return "token-from-swift"
    }
}

final class FakeDeviceIdFetcher: KotlinBase, com.hedvig.android.core.datastore.DeviceIdFetcher, @unchecked Sendable {
    func fetch() async throws -> String? { "device-from-swift" }
}

final class FakeLanguageSource: KotlinBase, com.hedvig.android.language.IosLanguageSource, @unchecked Sendable {
    func currentLanguage() -> com.hedvig.android.language.Language { .EN_SE }
}

final class RecordingLogSink: KotlinBase, IosLogSink, @unchecked Sendable {
    private let lock = NSLock()
    private var _lines: [String] = []
    var lines: [String] { lock.withLock { _lines } }

    func log(priority: LogPriority, tag: String?, message: String) {
        lock.withLock { _lines.append("\(priority) \(tag ?? "-") \(message)") }
    }
}

final class SwiftExportTests: XCTestCase {
    func testReadFailureKindsAndMemberFacingMessage() async {
        let probe = SwiftExportProbe()
        for (kind, memberFacing) in [(ReadFailureKind.NETWORK, false), (.UNAUTHENTICATED, false), (.OTHER, false), (.OTHER, true)] {
            do {
                _ = try await probe.failingRead(kind: kind, memberFacing: memberFacing)
                XCTFail("no error")
            } catch let failure as ReadFailure {
                print("ERRREPORT caught ReadFailure kind=\(failure.kind) memberFacingMessage=\(failure.memberFacingMessage ?? "nil") message=\(failure.message ?? "nil") cause=\(failure.cause.map { String(describing: type(of: $0)) } ?? "nil")")
                XCTAssertEqual(failure.kind, kind)
                XCTAssertEqual(failure.memberFacingMessage, memberFacing ? "Text for the member" : nil)
            } catch {
                XCTFail("caught \(type(of: error)) instead of ReadFailure")
            }
        }
    }

    func testKotlinReadMapsErrors() async {
        let probe = SwiftExportProbe()
        do {
            _ = try await kotlinRead { try await probe.failingRead(kind: .OTHER, memberFacing: true) }
        } catch let error as MemberFacingError {
            print("ERRREPORT kotlinRead MemberFacingError localizedDescription=\(error.localizedDescription)")
            XCTAssertEqual(error.localizedDescription, "Text for the member")
        } catch {
            XCTFail("caught \(error)")
        }
        do {
            _ = try await kotlinRead { try await probe.failingRead(kind: .NETWORK, memberFacing: false) }
        } catch let error as GraphQLErrorStandIn {
            print("ERRREPORT kotlinRead network -> \(error)")
        } catch {
            XCTFail("caught \(error)")
        }
    }

    func testCancellingTheTaskCancelsTheCoroutine() async throws {
        // KotlinBase is not Sendable, so a Kotlin object cannot be captured by a Task closure in Swift 6 mode without this.
        nonisolated(unsafe) let probe = SwiftExportProbe()
        let before = probe.cancelledReads
        let task = Task { try await probe.slowRead() }
        try await Task.sleep(for: .milliseconds(300))
        let start = Date()
        task.cancel()
        do {
            _ = try await task.value
            XCTFail("read finished")
        } catch {
            print("CANCELREPORT swift caught \(type(of: error)) isCancellationError=\(error is CancellationError) after \(Date().timeIntervalSince(start))s")
            XCTAssertTrue(error is CancellationError)
        }
        try await Task.sleep(for: .milliseconds(200))
        print("CANCELREPORT kotlin cancelled coroutines \(probe.cancelledReads - before)")
        XCTAssertEqual(probe.cancelledReads - before, 1)
    }

    func testFlowAsAsyncSequence() async throws {
        let probe = SwiftExportProbe()
        var values: [Int32] = []
        for try await value in probe.countTo(n: 5).asAsyncSequence() {
            values.append(value)
        }
        print("FLOWREPORT values=\(values)")
        XCTAssertEqual(values, [1, 2, 3, 4, 5])
    }

    func testCompatibilityAsyncFunctionStillCompiles() async throws {
        let probe = SwiftExportProbe()
        do {
            _ = try await asyncFunction(for: probe.failingRead(kind: .OTHER, memberFacing: false))
            XCTFail("no error")
        } catch let failure as ReadFailure {
            print("COMPATREPORT asyncFunction(for:) threw ReadFailure kind=\(failure.kind)")
        }
    }

    func testCompatibilityAsyncSequenceStillCompilesAndRuns() async throws {
        let probe = SwiftExportProbe()
        var values: [Int32] = []
        for try await value in asyncSequence(for: probe.countTo(n: 3)) {
            values.append(value)
        }
        print("COMPATREPORT asyncSequence(for:) values=\(values)")
        XCTAssertEqual(values, [1, 2, 3])
    }

    func testThrowsAnnotated() {
        let probe = SwiftExportProbe()
        do {
            _ = try probe.throwsAnnotated()
            XCTFail("no error")
        } catch {
            print("THROWREPORT @Throws caught \(type(of: error)): \(error)")
        }
    }

    /// Run on its own: expected to terminate the test process.
    func testZZThrowsUnannotated() throws {
        try XCTSkipUnless(ProcessInfo.processInfo.environment["RUN_CRASH"] != nil || CommandLine.arguments.contains("RUN_CRASH"), "crash probe")
        print("THROWREPORT calling unannotated")
        _ = SwiftExportProbe().throwsUnannotated()
        print("THROWREPORT unannotated returned")
    }

    func testSwiftImplementationsAreCalledByKotlin() async throws {
        let sink = RecordingLogSink()
        IosLogcatLogger.Companion.shared.install(sink: sink, minimumPriority: .VERBOSE)
        let holder = HedvigShared.createIosGraphHolder(
            appFlavor: .Staging,
            accessTokenFetcher: FakeAccessTokenFetcher(),
            deviceIdFetcher: FakeDeviceIdFetcher(),
            languageSource: FakeLanguageSource(),
            networkLogPolicy: .init(logsHttpBodies: false, logsGraphqlData: false, logsGraphqlErrors: true)
        )
        let result = try await SwiftExportProbe().callInputs(holder: holder)
        print("IFACEREPORT \(result)")
        print("IFACEREPORT sink lines=\(sink.lines)")
        XCTAssertEqual(result, "token=token-from-swift device=device-from-swift language=en-SE")
        XCTAssertTrue(sink.lines.contains { $0.contains("inputs called") })
        // The service resolves from the same graph without a request.
        _ = holder.publicImportantMessagesService()
    }

    func testDataClassEqualityHashAndDescription() {
        let a = AccessToken(token: "t", expiryInSeconds: 60)
        let b = AccessToken(token: "t", expiryInSeconds: 60)
        print("EQREPORT a==b \(a == b) a.isEqual(b) \(a.isEqual(b)) hashEqual \(a.hash == b.hash) description=\(a.description) copy=\(a.copy(token: "u", expiryInSeconds: 1).description)")
        XCTAssertTrue(a.isEqual(b))
    }

    /// KT-90382 repro: 10,000 returned Kotlin objects, then count the live ones.
    func testReturnedModelsAreReleased() {
        let probe = SwiftExportProbe()
        let liveBefore = probe.liveTrackedModels()
        let heapBefore = probe.kotlinHeapBytes()
        for i in 0..<10_000 {
            autoreleasepool {
                let model = probe.trackedModel(index: Int32(i))
                XCTAssertEqual(model.index, Int32(i))
            }
        }
        for i in 0..<10_000 {
            autoreleasepool {
                _ = probe.message(index: Int32(i)).id
            }
        }
        RunLoop.current.run(until: Date().addingTimeInterval(1))
        let liveAfter = probe.liveTrackedModels()
        let heapAfter = probe.kotlinHeapBytes()
        print("LEAKREPORT swiftexport liveBefore=\(liveBefore) liveAfter=\(liveAfter) heapBefore=\(heapBefore) heapAfter=\(heapAfter)")
        XCTAssertLessThan(liveAfter - liveBefore, 100)
    }
}
