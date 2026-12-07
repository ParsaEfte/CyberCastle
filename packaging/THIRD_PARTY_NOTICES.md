# Cyber Castle third-party notices

The files in this directory document third-party components. They do not grant
a license to Cyber Castle's source code.

- jMonkeyEngine 3.7.0-stable uses the BSD 3-Clause license. Engine modules,
  built-in shaders, and engine assets ship in their original dependency JARs.
- Gson 2.9.1 uses the Apache License 2.0.
- LWJGL 3.3.3 uses the BSD 3-Clause license. Its native libraries include GLFW
  (zlib/libpng), jemalloc (BSD 2-Clause), and OpenAL Soft (LGPL 2.1 or later).
  The LWJGL native JARs retain their original source-revision metadata.
- lwjgl3-awt 0.1.8 includes its upstream license in META-INF/LICENSE.
- The bundled OpenJDK runtime retains its legal/ directory. The runtime
  release file identifies the exact vendor, version, and source revision.

Before public distribution, provide access to corresponding source with the
binary downloads for the shipped OpenJDK and OpenAL Soft builds. Keep the
dependency JARs separate so OpenAL Soft can be replaced independently. See docs/RELEASING.md for the publication gate.

## Game asset provenance

- `sounds/shoot.wav` matches `alienshoot1.wav` from Robin Lamb's [Space Shoot Sounds](https://opengameart.org/content/space-shoot-sounds), CC0. SHA-256 `0d641e6ef073f18e6919884fa1c67356ee880ad5dfca4924ed675148dcb8986d`.
- `sounds/explosion.wav` matches `explosion_1.wav` from Kutejnikov's [Explosion](https://opengameart.org/content/explosion-8), CC0. SHA-256 `8f91a1e428c5833f1a4881827396dc90725e464b76b402ca1314e8d871a51035`.
- The nine `Textures/Explosion` PNGs match the corresponding [Kenney Smoke Particles archive mirror](https://github.com/GeorgeQLe/assets-vfx-particles/tree/main/assets/kenney/smoke-particles/PNG/Explosion) by Git blob hash. [Kenney documents the pack as CC0](https://kenney.nl/assets/smoke-particles).
- All 12 GLBs and the colormap in `Models/` match the [Kenney Modular Dungeon Kit archive mirror](https://github.com/OmniTender-Systems/game-3d-assets/tree/main/vendor/kenney/modular-dungeon-kit) by Git blob hash. [Kenney documents the kit as CC0](https://kenney.nl/assets/modular-dungeon-kit).
- AppImage builds also contain the [AppImage Type 2 runtime](https://github.com/AppImage/type2-runtime) and the bundled MIT notice.
