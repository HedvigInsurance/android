import HedvigShared
import XCTest

/// KT-90382 repro against the Objective-C export: 10,000 returned Kotlin objects, then count the live ones.
final class LeakTests: XCTestCase {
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
        // Let deferred releases drain before counting.
        RunLoop.current.run(until: Date().addingTimeInterval(1))
        let liveAfter = probe.liveTrackedModels()
        let heapAfter = probe.kotlinHeapBytes()
        print("LEAKREPORT objc liveBefore=\(liveBefore) liveAfter=\(liveAfter) heapBefore=\(heapBefore) heapAfter=\(heapAfter)")
        XCTAssertLessThan(liveAfter - liveBefore, 100)
    }
}
