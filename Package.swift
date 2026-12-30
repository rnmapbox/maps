// swift-tools-version: 6.0

// Swift Package Manager manifest, used by React Native's SwiftPM autolinking
// (React Native 0.88 and newer). CocoaPods builds use the podspec instead.
//
// SwiftPM cannot compile Swift and Objective-C++ in one target, so the library
// builds as three:
//
//   RNMBXSwiftLog  (Objective-C)    RCTSwiftLog, the only Objective-C code the Swift sources call
//   rnmapbox_maps  (Swift)          every Swift file under ios/RNMBX
//   RNMBXObjC      (Objective-C++)  the Fabric component views, the TurboModules and cpp/
//
// The Swift target keeps the module name CocoaPods gives the pod, so the name of
// the generated header (rnmapbox_maps-Swift.h) and the runtime names of the
// Swift classes stay the same.
//
// RNMBXObjC uses the Swift classes through that header. A target cannot see the
// header Xcode generates for another target of the package, so
// spm-headers/rnmapbox_maps-Swift.h is a checked-in copy. Regenerate it when the
// @objc API of the Swift sources changes, with
// scripts/ci/check-swiftpm-header.sh --update.

import Foundation
import PackageDescription

let mapboxMapsURL = "https://github.com/mapbox/mapbox-maps-ios.git"

// The Mapbox Maps SDK requirement is "mapbox.ios" in package.json, the same field the
// podspec reads, written the CocoaPods way ("~> 11.33.0", "~> 11.33" or "= 11.33.0").
let packageJSON = try! JSONSerialization.jsonObject(
    with: Data(contentsOf: URL(fileURLWithPath: Context.packageDirectory).appendingPathComponent("package.json"))
) as! [String: Any]
let mapboxMapsRequirement = ((packageJSON["mapbox"] as! [String: Any])["ios"] as! String)
    .trimmingCharacters(in: .whitespaces)

let mapboxMaps: Package.Dependency = {
    let optimistic = mapboxMapsRequirement.hasPrefix("~>")
    let number = mapboxMapsRequirement
        .trimmingCharacters(in: CharacterSet(charactersIn: "~>= "))
    let components = number.split(separator: ".")
    if optimistic, components.count == 3, let version = Version(number) {
        return .package(url: mapboxMapsURL, .upToNextMinor(from: version))
    }
    if optimistic, components.count == 2, let version = Version(number + ".0") {
        return .package(url: mapboxMapsURL, .upToNextMajor(from: version))
    }
    if !optimistic, let version = Version(number) {
        return .package(url: mapboxMapsURL, exact: version)
    }
    fatalError("Can't turn mapbox.ios '\(mapboxMapsRequirement)' from package.json into a Swift package requirement")
}()

let reactHeaders: [Target.Dependency] = [
    .product(name: "ReactHeaders", package: "ReactNative"),
    .product(name: "ReactNativeHeaders", package: "ReactNative"),
    .product(name: "ReactNativeDependenciesHeaders", package: "ReactNative"),
    .product(name: "ReactAppHeaders", package: "React-GeneratedCode"),
]

// All targets are rooted at "." so that they can share ios/RNMBX. Everything
// else the npm package ships (android, src, lib, ...) is excluded.
let usedRootEntries: Set<String> = ["ios", "cpp", "spm-headers", "spm-support", "Package.swift"]
let unusedRootEntries = try! FileManager.default.contentsOfDirectory(atPath: Context.packageDirectory)
    .filter { !usedRootEntries.contains($0) }
    .sorted()

// Every regular file under ios/ and cpp/, as a path from the package root.
let nativeFiles: [String] = ["ios", "cpp"].flatMap { folder -> [String] in
    let base = URL(fileURLWithPath: Context.packageDirectory).appendingPathComponent(folder)
    return try! FileManager.default.subpathsOfDirectory(atPath: base.path)
        .filter { !$0.contains(".xcodeproj") }
        .filter {
            (try? base.appendingPathComponent($0).resourceValues(forKeys: [.isRegularFileKey]))?.isRegularFile == true
        }
        .map { folder + "/" + $0 }
}.sorted()

let logSources = ["ios/RNMBX/RCTSwiftLog.m"]
let swiftSources = nativeFiles.filter { $0.hasSuffix(".swift") }
let objcSources = nativeFiles.filter { path in
    [".m", ".mm", ".cpp"].contains { path.hasSuffix($0) } && !logSources.contains(path)
}
let headers = nativeFiles.filter { $0.lowercased().hasSuffix(".h") }

// What a target has to exclude: the Xcode project the package ships and every
// file under ios/ and cpp/ that is not one of its sources. Headers stay, except
// for the Swift target, which must not contain any.
let unused: ([String], Bool) -> [String] = { sources, keepingHeaders in
    let kept = Set(sources).union(keepingHeaders ? headers : [])
    return unusedRootEntries + ["ios/RNMBX.xcodeproj"] + nativeFiles.filter { !kept.contains($0) }
}

let cDefines: [CSetting] = [
    .define("DEBUG", .when(configuration: .debug)),
    .define("NDEBUG", .when(configuration: .release)),
]
let cxxDefines: [CXXSetting] = [
    .define("DEBUG", .when(configuration: .debug)),
    .define("NDEBUG", .when(configuration: .release)),
]
let headerSearchPaths = [
    "ios/RNMBX",
    "ios/RNMBX/Utils",
    // The custom shadow node of RNMBXMarkerViewContent, included as
    // <react/renderer/components/rnmapbox_maps_specs/...>.
    "cpp",
    // rnmapbox_maps-Swift.h and the forwarding header for "rnmapbox_maps_specs.h".
    "spm-headers",
]

let package = Package(
    name: "rnmapbox_maps",
    platforms: [.iOS("15.1")],
    products: [
        .library(
            name: "rnmapbox_maps",
            targets: ["RNMBXSwiftLog", "rnmapbox_maps", "RNMBXObjC"]
        ),
    ],
    dependencies: [
        .package(name: "ReactNative", path: "../../../../xcframeworks"),
        .package(name: "React-GeneratedCode", path: "../../../ios"),
        mapboxMaps,
        // The Swift sources import Turf themselves. Mapbox Maps pins the version it works with.
        .package(url: "https://github.com/mapbox/turf-swift.git", from: "4.0.0"),
    ],
    targets: [
        .target(
            name: "RNMBXSwiftLog",
            dependencies: reactHeaders,
            path: ".",
            exclude: unused(logSources, true) + ["spm-support", "spm-headers/public", "spm-headers/rnmapbox_maps-Swift.h", "spm-headers/rnmapbox_maps_specs.h"],
            sources: logSources,
            publicHeadersPath: "spm-headers/log-public",
            cSettings: cDefines
        ),
        .target(
            name: "rnmapbox_maps",
            dependencies: [
                "RNMBXSwiftLog",
                .product(name: "MapboxMaps", package: "mapbox-maps-ios"),
                .product(name: "Turf", package: "turf-swift"),
            ] + reactHeaders,
            path: ".",
            exclude: unused(swiftSources, false) + ["spm-headers"],
            sources: swiftSources + ["spm-support"],
            swiftSettings: [
                // The Podfile hook $RNMapboxMaps.post_install sets this for Mapbox Maps 11.
                // RCT_NEW_ARCH_ENABLED is not defined anywhere in this manifest: no source under
                // ios/ or cpp/ checks it, the library is New Architecture only.
                .define("RNMBX_11"),
            ]
        ),
        .target(
            name: "RNMBXObjC",
            dependencies: ["rnmapbox_maps", "RNMBXSwiftLog"] + reactHeaders,
            path: ".",
            exclude: unused(objcSources, true) + ["spm-support", "spm-headers/log-public"],
            sources: objcSources,
            publicHeadersPath: "spm-headers/public",
            cSettings: cDefines + headerSearchPaths.map { .headerSearchPath($0) },
            cxxSettings: cxxDefines + headerSearchPaths.map { .headerSearchPath($0) }
        ),
    ],
    swiftLanguageModes: [.v5],
    cxxLanguageStandard: .cxx20
)
