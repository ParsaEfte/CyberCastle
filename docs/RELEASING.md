# Building and verifying the desktop release

Maven’s project version is authoritative. The filtered build metadata drives the title bar and main-menu version, and the native packaging script uses the same POM version for filenames and installer metadata.

## Native builds

Install JDK 21, Maven, and Python 3.12 or newer on the target operating system. Set `JAVA_HOME` to the JDK. Maven packages the game and its unmodified dependency JARs in `target/desktop-input/`. Native packages use a jlink image with Java desktop, logging, management, crypto, and LWJGL’s required JDK modules.

```sh
mvn test
mvn package
python3 packaging/build.py --target macOS-arm64 --output target/release --graphical
```

Use `macOS-x64`, `Windows-x64`, or `Linux-x64` on those hosts. Windows needs WiX 3.14 on PATH. Linux needs `dpkg-dev` and `fakeroot`. Under a headless Linux display, run the script through Xvfb with Mesa. Passing a verified `--appimagetool` and the matching `APPIMAGETOOL_RUNTIME_FILE` enables AppImage output. Otherwise the Linux build produces a portable tar.gz in addition to the DEB.

The packaging script verifies the game JAR, Java modules and notices, and platform-specific LWJGL natives. It runs the native launchers with Java configuration variables cleared, including a DMG copy or DEB extract on those platforms. The optional graphical check renders the menu with audio disabled and exits normally. It does not represent a full gameplay or manual installer test. The existing macOS game runners cover those gameplay paths separately.

## Publishing

The [Desktop release workflow](../.github/workflows/release.yml) validates packages on Windows x64, macOS Apple Silicon, macOS Intel, and Linux x64. Commit pushes to main and manual dispatch can run validation without publishing binaries. The release tag must match the POM version. The publishing job requires all four package jobs, a public repository, and documented redistribution clearance. It attaches SHA-256 digests and corresponding Temurin and OpenAL Soft source archives.

Before pushing `v1.0.0`, check the native verification results, asset provenance, and license requirements. Set the repository Actions variable `BINARY_REDISTRIBUTION_CLEARED` to `true` after confirming the redistribution review. Keep the official tag unused until the checks are complete. No credentials belong in the repository. Apple Developer ID signing and notarization require an authorized signing identity and credentials.

Read the [asset audit and third-party notices](../packaging/THIRD_PARTY_NOTICES.md) before publishing.
