// swift-tools-version: 6.0
import PackageDescription

// Baseline: the Objective-C export HedvigShared.xcframework (copied in, gitignored), for the leak repro.
let package = Package(
    name: "ObjCProbe",
    platforms: [.iOS(.v17)],
    products: [.library(name: "ObjCProbe", targets: ["ObjCProbe"])],
    targets: [
        .binaryTarget(name: "HedvigShared", path: "HedvigShared.xcframework"),
        .target(name: "ObjCProbe", dependencies: ["HedvigShared"]),
        .testTarget(name: "ObjCProbeTests", dependencies: ["ObjCProbe", "HedvigShared"]),
    ]
)
