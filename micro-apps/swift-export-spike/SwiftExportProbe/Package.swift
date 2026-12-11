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
    ],
    targets: [
        .target(
            name: "SwiftExportProbe",
            dependencies: [.product(name: "HedvigSharedLibrary", package: "Release")]
        ),
        .testTarget(name: "SwiftExportProbeTests", dependencies: ["SwiftExportProbe"]),
    ]
)
