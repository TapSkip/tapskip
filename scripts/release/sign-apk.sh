#!/usr/bin/env bash
# Signs an APK and verifies the result. Runs in the build image, in a container of its own: no
# network, and no Gradle plugin or library that could read the key.
#
# The keystore is decoded into KEY_DIR, which must be in memory (tmpfs), so that it never reaches
# a disk. The passwords are read by apksigner from the environment: they appear in no command line.
# Usage: sign-apk.sh <unsigned apk> <signed apk>
set -euo pipefail
umask 077

unsigned=$1
signed=$2
build_tools="$ANDROID_HOME/build-tools/37.0.0"

for name in KEY_DIR SIGNING_KEYSTORE_BASE64 SIGNING_KEYSTORE_PASSWORD SIGNING_KEY_ALIAS \
    SIGNING_KEY_PASSWORD; do
    if [[ -z ${!name:-} ]]; then
        echo "$name is not set." >&2
        exit 1
    fi
done
if [[ $(stat --file-system --format=%T "$KEY_DIR") != tmpfs ]]; then
    echo "$KEY_DIR is not in memory." >&2
    exit 1
fi

keystore="$KEY_DIR/release.keystore"
trap 'rm -f "$keystore"' EXIT
# The secret may have been copied with line breaks.
base64 --decode --ignore-garbage <<< "$SIGNING_KEYSTORE_BASE64" > "$keystore"

"$build_tools/zipalign" -c -P 16 4 "$unsigned"
"$build_tools/apksigner" sign \
    --ks "$keystore" \
    --ks-key-alias "$SIGNING_KEY_ALIAS" \
    --ks-pass env:SIGNING_KEYSTORE_PASSWORD \
    --key-pass env:SIGNING_KEY_PASSWORD \
    --out "$signed" \
    "$unsigned"
"$build_tools/apksigner" verify --verbose --print-certs "$signed"
# umask made it private to root, but the next step runs as another user.
chmod 644 "$signed"
