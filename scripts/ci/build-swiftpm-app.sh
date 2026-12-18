#!/bin/bash
# Builds a new React Native app that gets @rnmapbox/maps through React Native's Swift Package
# Manager setup, from the packed library, for the iOS simulator. The example app uses CocoaPods,
# so this is what covers Package.swift.
#
#   scripts/ci/build-swiftpm-app.sh <work folder>
#
# Environment:
#   RN_VERSION     React Native version of the app, 0.88 or newer (default: 0.89.0)
#   CONFIGURATION  Xcode configuration (default: Release)
#
# The app is left in <work folder>/RNMBXSwiftPM and the build in <work folder>/DerivedData, which
# is the folder scripts/ci/check-swiftpm-header.sh takes.
set -euo pipefail

work="${1:?usage: $0 <work folder>}"
rn_version="${RN_VERSION:-0.89.0}"
configuration="${CONFIGURATION:-Release}"
repo="$(cd "$(dirname "$0")/../.." && pwd)"
app_name=RNMBXSwiftPM

mkdir -p "$work"
work="$(cd "$work" && pwd)"

echo "== Pack @rnmapbox/maps"
(cd "$repo" && yarn bob build && yarn pack --out "$work/rnmapbox-maps.tgz")

echo "== Create a React Native $rn_version app"
rm -rf "${work:?}/$app_name"
(cd "$work" && npx --yes @react-native-community/cli@latest init "$app_name" \
  --version "$rn_version" --pm npm --skip-git-init --install-pods false)

cd "$work/$app_name"
injected="ios/$app_name.xcodeproj/.spm-injected.json"
# `--install-pods false` leaves the template's CocoaPods project in place on every React Native
# version, so the move to Swift Package Manager is done here, the same way for all of them.
echo "== Move the app from CocoaPods to Swift Package Manager"
npx react-native spm add --deintegrate
if [ ! -f "$injected" ]; then
  echo "The app does not use Swift Package Manager (no $injected)." >&2
  exit 1
fi

echo "== Add @rnmapbox/maps"
npm install "$work/rnmapbox-maps.tgz"
cat > App.tsx <<'EOF'
import React from 'react';
import Mapbox from '@rnmapbox/maps';

export default function App() {
  return (
    <Mapbox.MapView style={{flex: 1}}>
      <Mapbox.Camera zoomLevel={10} centerCoordinate={[19.95, 50.05]} />
    </Mapbox.MapView>
  );
}
EOF
npx react-native spm update

echo "== Build for the simulator ($configuration)"
xcodebuild -version
xcodebuild \
  -project "ios/$app_name.xcodeproj" \
  -scheme "$app_name" \
  -configuration "$configuration" \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath "$work/DerivedData" \
  ARCHS=arm64 ONLY_ACTIVE_ARCH=NO \
  build
