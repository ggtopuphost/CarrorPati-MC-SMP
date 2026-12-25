#!/usr/bin/env sh
# CarorPati SMP Gradle 9.9.4 bootstrap wrapper for Android Termux / Linux
set -eu

GRADLE_VERSION="9.9.4"
DIST_URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
WRAPPER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}/wrapper/dists/gradle-${GRADLE_VERSION}-bin"
GRADLE_BIN="${WRAPPER_HOME}/gradle-${GRADLE_VERSION}/bin/gradle"

if ! command -v java >/dev/null 2>&1; then
    echo "ERROR: java not found. Install OpenJDK 25 in Termux: pkg install openjdk-25" >&2
    exit 1
fi

if [ ! -x "$GRADLE_BIN" ]; then
    echo "Downloading Gradle ${GRADLE_VERSION} (no root required)..."
    mkdir -p "$WRAPPER_HOME"
    TMP_ZIP="$(mktemp "${TMPDIR:-/tmp}/gradle-${GRADLE_VERSION}.XXXXXX.zip")"
    if command -v curl >/dev/null 2>&1; then
        curl -fsSL "$DIST_URL" -o "$TMP_ZIP"
    elif command -v wget >/dev/null 2>&1; then
        wget -qO "$TMP_ZIP" "$DIST_URL"
    else
        echo "ERROR: Neither curl nor wget found. Run: pkg install wget" >&2
        rm -f "$TMP_ZIP"
        exit 1
    fi
    unzip -q -o "$TMP_ZIP" -d "$WRAPPER_HOME"
    rm -f "$TMP_ZIP"
    chmod +x "$GRADLE_BIN"
fi

exec "$GRADLE_BIN" "$@"
