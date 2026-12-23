#!/usr/bin/env bash
# Checks that an APK is TapSkip in the version of a release tag. Runs in the build image.
# Usage: check-version.sh <apk> <tag>
set -euo pipefail

apk=$1
tag=$2
build_tools="$ANDROID_HOME/build-tools/37.0.0"

if [[ ! $tag =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
    echo "The tag '$tag' does not follow the vX.Y.Z format." >&2
    exit 1
fi

badging=$("$build_tools/aapt2" dump badging "$apk")
package=$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<< "$badging")
version=$(sed -n "s/^package: .* versionName='\([^']*\)'.*/\1/p" <<< "$badging")

if [[ $package != io.github.tapskip ]]; then
    echo "The APK is '$package', not io.github.tapskip." >&2
    exit 1
fi
if [[ v$version != "$tag" ]]; then
    echo "The APK has version '$version', but the tag is '$tag'." >&2
    exit 1
fi
echo "$package $version matches $tag."
