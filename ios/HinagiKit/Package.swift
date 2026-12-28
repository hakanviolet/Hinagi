// swift-tools-version: 6.0
// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import PackageDescription

let package = Package(
    name: "HinagiKit",
    defaultLocalization: "en",
    platforms: [.iOS(.v15), .macOS(.v13)],
    products: [.library(name: "HinagiKit", targets: ["HinagiKit"])],
    targets: [
        .target(name: "HinagiKit", resources: [.process("Resources")]),
        .testTarget(name: "HinagiKitTests", dependencies: ["HinagiKit"]),
    ]
)
