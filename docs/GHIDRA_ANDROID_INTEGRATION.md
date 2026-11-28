# Compact Ghidra Android integration (V79-R8)
Status: design only; no Ghidra binary bundled.
Evidence: r2ghidra master README blob c46ab7c62082357f2fc86e32bdc89da1580edc7d; meson.build blob 4215e2b39d073a6bd8daa9c89e064507c2744a9e. Existing Android build script blob 6739ae5e20861d199da2be2363b1d3241b357438.
Upstream candidate: r2ghidra 6.2.6, r_core >=6.1.4, ghidra-native >=0.7.3, C++20. These are observed requirements, not validated pins.
Keep existing pdc separately labeled Radare2 pseudocode. Do not label output Ghidra unless a real pdg invocation succeeds.
Build gates:
1. Resolve immutable compatible radare2, sdb, r2ghidra and ghidra-native commits and licenses.
2. Build host SLEIGH compiler; generate ARM/AARCH64 language assets on host. Verify actual upstream build supports selected assets before pruning.
3. Resolve static R2 versus shared plugin linkage; cross compile Android API 26 ARM64 with NDK and 16 KiB LOAD alignment. Verify DT_NEEDED closure and plugin ABI.
4. Package trusted plugin and language assets with hashes; no runtime downloads or arbitrary plugin loading. Preserve existing offline manifest.
5. Run on-device plugin discovery and pdgj on a known ARM64 fixture. Validate nonempty code and no errors; compare fixture hash before/after. Test missing plugin, missing language, timeout, cancellation and output cap.
6. UI: compact Decompile tab, explicit R2/Ghidra selector, functions, pseudocode, disassembly, graph and evidence. Disable Ghidra until probe succeeds; no silent fallback.
7. Verify APK signature, ABI, launch, and license/source distribution obligations (r2ghidra LGPL-3.0-only; ghidra-native Apache-2.0; other dependencies separately).
No root, no deployment, no main merge. Existing native build remains unchanged until compatible dependency set is verified.
