# IriOptic Rust migration — Stage 3 (Inspector diagnostics)

## Rust inspector
- Validates ZIP opening and reports entry read errors.
- Counts GLSL, vertex/fragment shader files, JSON and manifest.
- Scans eligible text files (up to 2 MiB each) for `#version`, quoted `#include` paths and basic program hints.
- Reports unresolved includes using a ZIP-relative path check.
- Warns about a possible extra top-level folder and labels the pack `SE_VE_COMPLETO`, `TIENE_PROBLEMAS` or `NO_PARECE_SHADER_JAVA`.
- Keeps Rust as CPU-side tooling; Sphynix remains the renderer.

## Important limitations
- Heuristic report, not a Java shader compiler or Sphynix compatibility test.
- Include resolution is simple relative-path matching; macro includes, engine-specific include roots and conditional compilation may produce false positives.
- Program hints are lines containing program-like tokens, not a complete program inventory.
- A complete-looking ZIP may still fail in Minecraft or Sphynix.
- No APK build or device runtime test is claimed by this source update.

## Build
Requires Rust stable, Android NDK, target `aarch64-linux-android`, `cargo-ndk`, Android SDK and Gradle. Run `./build.sh`; inspect `build.log` if it fails.
