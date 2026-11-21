// swift-tools-version: 6.0
// MyPBKit: models, API client and formatting shared by the iPhone app and,
// later, the Apple Watch app and widgets. No UI code here.
import PackageDescription

let package = Package(
    name: "MyPBKit",
    defaultLocalization: "it",
    platforms: [
        .iOS(.v17),
        .watchOS(.v10),
        .macOS(.v14), // lets `swift test` run on the Mac host
    ],
    products: [
        .library(name: "MyPBKit", targets: ["MyPBKit"]),
    ],
    targets: [
        .target(name: "MyPBKit"),
        .testTarget(
            name: "MyPBKitTests",
            dependencies: ["MyPBKit"],
            resources: [.copy("Fixtures")]
        ),
    ]
)
