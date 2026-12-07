# Cyber Castle v1.0.0 — Enter the Battlefield

Cyber Castle’s first official version puts you in the gunner’s seat. Choose a chassis, fight through six 3D battlefields, and bring salvage back to the Tank Garage to prepare for the next encounter.

- Explore Cyber Castle, Desert Outpost, Abandoned City, Forest Valley, Frozen Fortress, and Industrial Complex.
- Drive Scout, Assault, Titan, Artillery, or Phantom. Configure two weapons from seven options, from the Rapid Autocannon to the EMP Launcher.
- Aim independently of the hull and switch between 1×, 2×, and 4× optics. Use radar, the tactical map, and waypoints to plan your route.
- Collect loot, equip modules, and save loadout presets. Existing saves migrate without deleting the original profile.
- Fight perceptive enemy squads and elites in Standard Battle or three-wave Survival. Challenge Iron Behemoth, Frost Sentinel, and Cyber Overlord in multi-phase boss encounters.

![First-person combat](https://raw.githubusercontent.com/ParsaEfte/CyberCastle/v1.0.0/docs/screenshots/first-person-combat.png)
![3D Tank Garage](https://raw.githubusercontent.com/ParsaEfte/CyberCastle/v1.0.0/docs/screenshots/tank-garage.png)

## Install and play

Each installer or portable package includes a Java 21 runtime and the native game libraries. Pick the package for your operating system and processor.

| Platform | Installation |
| --- | --- |
| Windows x64 | Run the EXE installer, then launch Cyber Castle from the Start menu. The installer offers a directory choice and an optional desktop shortcut. |
| macOS Apple Silicon or Intel | Open the matching DMG, drag Cyber Castle into Applications, eject the disk image, then launch the app from Applications. |
| Linux x64 | On Debian or Ubuntu, install the DEB with your package manager and open Cyber Castle from the applications menu. For the portable download, make the AppImage executable and open it. If the release provides a tar.gz instead, extract it and open `CyberCastle/bin/CyberCastle`. |

Windows installers can show a SmartScreen warning. macOS packages use local code signing where jpackage supplies it and carry no Apple Developer ID notarization. Verify the SHA-256 digest before opening a download. If Gatekeeper blocks a verified copy, follow [Apple’s supported application-opening instructions](https://support.apple.com/en-us/102445).

Linux needs compatible OpenGL drivers, X11 or XWayland, and the system libraries listed in [the installation guide](https://github.com/ParsaEfte/CyberCastle/blob/v1.0.0/docs/INSTALL.md). That guide also covers AppImage FUSE requirements and player data locations.

## Verification and known limitations

The release pipeline runs the 64 game tests and two profile migration tests on Java 21. Native launcher checks confirm the bundled runtime and GLFW on each package target. The Linux pipeline runs a rendered startup and shutdown with Mesa under Xvfb. Unsigned macOS Apple Silicon DMG startup was also verified on an Apple Silicon desktop.

Manual installation and graphical gameplay on Windows and Intel macOS remain unverified. Long-duration soak testing and manual balance remain open. Narrow maze corridors may cause temporary AI crowding, and boss shields use timed effects.

[Report a bug](https://github.com/ParsaEfte/CyberCastle/issues/new) with your OS, processor, package filename, steps to reproduce, and any relevant game log. Remove personal data before attaching a log.
