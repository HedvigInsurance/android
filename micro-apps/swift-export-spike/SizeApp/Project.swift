import ProjectDescription

// Release device builds for the size comparison: the same small app without Kotlin, with the Objective-C framework
// (static, as Ugglan links it) and with the Swift export package. The ObjC and SE apps call the same Kotlin surface.
let settings: SettingsDictionary = [
    "SWIFT_VERSION": "6.3",
    "CODE_SIGNING_ALLOWED": "NO",
    "DEAD_CODE_STRIPPING": "YES",
]

func app(_ name: String, _ dependencies: [TargetDependency]) -> Target {
    .target(
        name: name,
        destinations: .iOS,
        product: .app,
        bundleId: "com.example.spike.\(name.lowercased())",
        deploymentTargets: .iOS("18.0"),
        infoPlist: .extendingDefault(with: ["UILaunchScreen": [:]]),
        sources: ["\(name.dropFirst(3))/**"],
        dependencies: dependencies,
        settings: .settings(base: settings)
    )
}

let project = Project(
    name: "SizeApp",
    packages: [
        .local(path: "../../../app/umbrella/build/SwiftPackage/Release"),
        .local(path: "../KMP-NativeCoroutines-1.0.6"),
    ],
    targets: [
        app("AppNone", []),
        app("AppObjC", [.xcframework(path: "../ObjCProbe/HedvigShared.xcframework"), .package(product: "KMPNativeCoroutinesAsync")]),
        app("AppSE", [.package(product: "HedvigSharedLibrary")]),
    ]
)
