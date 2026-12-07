# Installing Cyber Castle 1.0.0

Check the [official v1.0.0 release](https://github.com/ParsaEfte/CyberCastle/releases/tag/v1.0.0) for packages. Java 21 is included in each package. You can compare the SHA-256 digest of your file with [SHA256SUMS.txt](https://github.com/ParsaEfte/CyberCastle/releases/download/v1.0.0/SHA256SUMS.txt).

## Windows x64

Run the Windows x64 EXE, choose an install location, and launch **Cyber Castle** from the Start Menu. The installer can also create a desktop shortcut. Windows Settings can uninstall the game. Use a Windows x64 PC with current graphics drivers that support OpenGL 3.2 or newer. Windows may flag the unsigned installer, so check the filename and digest before opening it.

## macOS

In **About This Mac**, check whether your processor is an Apple chip or Intel. Open the corresponding ARM64 or x64 DMG and drag **Cyber Castle** into **Applications**. Eject the image and launch Cyber Castle from Applications. The app is designed for an OpenGL-capable macOS desktop. See [Apple’s supported opening workflow](https://support.apple.com/en-us/102445) for a verified download that Gatekeeper blocks. The packages are currently unnotarized.

## Linux x64

Use a 64-bit Linux desktop with current OpenGL 3.2 drivers and an X11 or XWayland session. Packages are built against Ubuntu 22.04. A compatible system needs the X11 client libraries (including XRandR, XInput, Xcursor, Xinerama and XF86VidMode), libGL, and ALSA. The Debian package declares these dependencies.

- **DEB** — Open the package with your Debian or Ubuntu software installer. Launch **Cyber Castle** from the applications menu.
- **AppImage** — Set executable permission in your file manager, then open the AppImage. A working FUSE setup is required for normal mounting. Where mounting is unavailable, the AppImage also supports `--appimage-extract-and-run`.
- **Portable tar.gz** — Extract the archive and open `CyberCastle/bin/CyberCastle`. This is the fallback when the AppImage cannot be supplied.

## Player data

| Platform | Location |
| --- | --- |
| Windows | `%LOCALAPPDATA%/CyberCastle/` |
| macOS | `~/Library/Application Support/CyberCastle/` |
| Linux | `$XDG_DATA_HOME/CyberCastle/` or `~/.local/share/CyberCastle/` |

The game keeps inventory, Garage configuration, difficulty, and encounter records in `inventory.json`. Optional settings use `battle.properties`. Logs are in `logs/`. The first run copies legacy files from `~/.cyber-castle/` if the corresponding files do not exist in the new location. Updating or uninstalling the app leaves player data outside the installation.
