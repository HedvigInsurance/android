// swift-tools-version: 6.0
import PackageDescription

// Consumes the generated Swift export package the way Ugglan consumes the umbrella today: a git URL pinned to an
// exact tag. The URL is a throwaway local repo (see the spike report), so nothing is fetched from the network.
let package = Package(
    name: "RemoteConsumer",
    platforms: [.iOS("18.0")],
    products: [.library(name: "RemoteConsumer", targets: ["RemoteConsumer"])],
    dependencies: [
        .package(url: "file:///private/tmp/claude-501/s/326180172001/scratchpad/remote-umbrella", exact: "0.0.1"),
    ],
    targets: [
        .target(name: "RemoteConsumer", dependencies: [.product(name: "HedvigSharedLibrary", package: "remote-umbrella")]),
        .testTarget(name: "RemoteConsumerTests", dependencies: ["RemoteConsumer"]),
    ]
)
