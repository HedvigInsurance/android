// swift-tools-version: 6.0
import PackageDescription

// Consumes the Swift export package straight from the Gradle output (path dependency), in Swift 6 language mode like
// Ugglan (SWIFT_VERSION 6.3 in ugglan/Tuist/ProjectDescriptionHelpers/SwiftVersion.swift).
let package = Package(
    name: "SwiftExportProbe",
    platforms: [.iOS(.v18)],
    products: [.library(name: "SwiftExportProbe", targets: ["SwiftExportProbe"])],
    dependencies: [
        .package(path: "../../../app/umbrella/build/SwiftPackage/Release"),
        // A copy of the KMP-NativeCoroutines 1.0.6 checkout Ugglan resolves (gitignored).
        .package(path: "../KMP-NativeCoroutines-1.0.6"),
    ],
    targets: [
        .target(
            name: "SwiftExportProbe",
            dependencies: [
                .product(name: "HedvigSharedLibrary", package: "Release"),
                .product(name: "KMPNativeCoroutinesAsync", package: "KMP-NativeCoroutines-1.0.6"),
            ]
        ),
        .testTarget(name: "SwiftExportProbeTests", dependencies: ["SwiftExportProbe"]),
    ]
)
