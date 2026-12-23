#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
device="iPhone 17"
shot=""
while [ $# -gt 0 ]; do
  case "$1" in
    --device) device="$2"; shift 2 ;;
    --shot) shot="$2"; shift 2 ;;
    *) echo "usage: tools/ios-run.sh [--device <simulator name or udid>] [--shot <file.png>]" >&2; exit 2 ;;
  esac
done

app_id=com.bespectacledcyborg.remoteexplorer
xcrun simctl bootstatus "$device" -b >/dev/null
udid="$(xcrun simctl getenv "$device" SIMULATOR_UDID)"

xcodebuild -quiet -project "$root/iosApp/RemoteExplorer.xcodeproj" -scheme RemoteExplorer \
  -configuration Debug -sdk iphonesimulator -destination "id=$udid" \
  -derivedDataPath "$root/iosApp/build" \
  COMMIT_SHA="$(git -C "$root" rev-parse --short HEAD)" build

xcrun simctl install "$udid" "$root/iosApp/build/Build/Products/Debug-iphonesimulator/RemoteExplorer.app"
xcrun simctl launch --terminate-running-process "$udid" "$app_id"
if [ -n "$shot" ]; then
  sleep 5
  xcrun simctl io "$udid" screenshot "$shot"
fi
