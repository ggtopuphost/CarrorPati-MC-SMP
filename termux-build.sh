#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

echo "=================================================="
echo " CarorPati SMP 2.0.0 — Android Termux Build Script"
echo "=================================================="

echo "[1/5] Checking required Termux packages..."
if ! command -v java >/dev/null 2>&1 || ! command -v javac >/dev/null 2>&1; then
    pkg update -y
    pkg install -y openjdk-25 git wget unzip
fi

echo "[2/5] Verifying Java 25 toolchain..."
JAVA_VER="$(java -version 2>&1 | head -n 1)"
JAVAC_VER="$(javac -version 2>&1 | head -n 1)"
echo "  java  : ${JAVA_VER}"
echo "  javac : ${JAVAC_VER}"

if ! echo "${JAVAC_VER}" | grep -q "25"; then
    echo "ERROR: javac must be Java 25! Found: ${JAVAC_VER}" >&2
    exit 1
fi

echo "[3/5] Setting Termux memory limits..."
export JAVA_HOME="$(dirname "$(dirname "$(command -v javac)")")"
export GRADLE_OPTS="-Xmx1024m -Dorg.gradle.daemon=false -Dfile.encoding=UTF-8"

echo "[4/5] Building CarorPati-SMP-2.0.0.jar..."
chmod +x ./gradlew
./gradlew clean build --no-daemon --stacktrace

echo "[5/5] Verifying output artifact..."
JAR_PATH="build/libs/CarorPati-SMP-2.0.0.jar"
if [ -f "${JAR_PATH}" ]; then
    ls -lh "${JAR_PATH}"
    echo "SUCCESS: Copy ${JAR_PATH} into your Paper 1.21.11 plugins/ folder."
else
    echo "ERROR: Expected shaded JAR not found at ${JAR_PATH}" >&2
    exit 1
fi
