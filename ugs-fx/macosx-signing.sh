#!/bin/bash

# ------ MACOS SIGNING ------------------------------------------------------
# Functions for signing and notarizing the macOS application, sourced by the
# build-macosx-*.sh scripts. Without MACOS_SIGN_IDENTITY nothing is signed and
# the build works without any certificate.
#
# MACOS_SIGN_IDENTITY: full name of the certificate in the keychain, e.g.
#                      "Developer ID Application: Some Name (TEAMID)"
# MACOS_NOTARY_KEY:    path to the App Store Connect API key (.p8)
# MACOS_NOTARY_KEY_ID: the ID of the API key
# MACOS_NOTARY_ISSUER: the issuer ID of the API key

signing_enabled() {
  [ -n "${MACOS_SIGN_IDENTITY}" ]
}

notarization_enabled() {
  signing_enabled && [ -n "${MACOS_NOTARY_KEY}" ] && [ -n "${MACOS_NOTARY_KEY_ID}" ] && [ -n "${MACOS_NOTARY_ISSUER}" ]
}

# Signs the native macOS libraries inside the jar files of a directory. The
# notarization inspects the content of jars, but jpackage does not sign it.
sign_jar_natives() {
  local libs_dir work_dir jar entry entries
  signing_enabled || return 0
  libs_dir=$(cd "$1" && pwd)
  for jar in "$libs_dir"/*.jar; do
    # Debug symbols are not needed by the application and can not be notarized unsigned
    if unzip -Z1 "$jar" | grep -q '\.dSYM/'; then
      zip -q -d "$jar" '*.dSYM/*'
    fi
    entries=$(unzip -Z1 "$jar" | grep -E '\.(dylib|jnilib)$' || true)
    [ -n "$entries" ] || continue
    echo "Signing native libraries in $(basename "$jar")"
    work_dir=$(mktemp -d)
    while IFS= read -r entry; do
      unzip -q "$jar" "$entry" -d "$work_dir" || return 1
      codesign --force --timestamp --options runtime --sign "$MACOS_SIGN_IDENTITY" "$work_dir/$entry" || return 1
      (cd "$work_dir" && zip -q "$jar" "$entry") || return 1
    done <<< "$entries"
    rm -rf "$work_dir"
  done
}

# Signs the disk image, and has Apple notarize it when an API key is configured.
sign_and_notarize_dmg() {
  local dmg=$1
  if ! signing_enabled; then
    echo "MACOS_SIGN_IDENTITY is not set, the application is not signed"
    return 0
  fi
  codesign --force --timestamp --sign "$MACOS_SIGN_IDENTITY" "$dmg" || return 1

  if ! notarization_enabled; then
    echo "MACOS_NOTARY_KEY, MACOS_NOTARY_KEY_ID or MACOS_NOTARY_ISSUER is not set, the application is not notarized"
    return 0
  fi
  echo "Notarizing $dmg"
  xcrun notarytool submit "$dmg" --key "$MACOS_NOTARY_KEY" --key-id "$MACOS_NOTARY_KEY_ID" \
    --issuer "$MACOS_NOTARY_ISSUER" --wait || return 1
  # Fails if the notarization was rejected, "xcrun notarytool log <submission id>" tells why
  xcrun stapler staple "$dmg" || return 1
}
