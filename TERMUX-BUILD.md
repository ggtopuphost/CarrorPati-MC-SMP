# Android Termux Build Guide (Java 25)

No root access, no Docker, no desktop IDE, and no Node.js required.

## 1. Install Prerequisites

```bash
pkg update && pkg upgrade -y
pkg install -y openjdk-25 git wget unzip
```

## 2. Verify Java 25 Toolchain

```bash
java -version
javac -version
```

Both commands **must** report major version **25**. This project enforces `options.release.set(25)` and will not silently downgrade to Java 21.

## 3. Build the Shaded JAR

```bash
unzip CarorPati-SMP-2.0.0-source.zip -d carorpati-smp
cd carorpati-smp
chmod +x gradlew termux-build.sh
./gradlew clean build --no-daemon
```

Or run the automated script:

```bash
./termux-build.sh
```

## 4. Expected Artifact

```
build/libs/CarorPati-SMP-2.0.0.jar
```

Copy that JAR into your Paper 1.21.11 server's `plugins/` folder and restart the server.

## 5. Termux Memory Notes

`gradle.properties` already caps Gradle heap at `-Xmx1024m` and disables automatic JDK downloads (`org.gradle.java.installations.auto-download=false`). On devices with <4 GB RAM, keep `--no-daemon` enabled.
