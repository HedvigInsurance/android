import RemoteConsumer
import XCTest

final class RemoteConsumerTests: XCTestCase {
    func testPackageFromTaggedGitRepoRuns() async {
        let kind = await failingReadKind()
        print("REMOTEREPORT kind=\(kind)")
        XCTAssertEqual(kind, "UNAUTHENTICATED")
    }
}
