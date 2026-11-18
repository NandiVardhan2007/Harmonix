# Harmonix Desktop Rust & C++ Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Migrate the Harmonix Desktop application from Electron to a high-performance Rust architecture using Tauri v2, backed by a native C++ acceleration library (`harmonix_accel`) for SIMD DES-ECB crypto decryption, multi-threaded local music scanning, and audio DSP, strictly adhering to the 265 rules in `/rust-skills`.

**Architecture:** 
The desktop runtime is replaced with Tauri v2 (Rust 2024 edition). A native C++ library (`harmonix_accel`) is compiled via the `cc` crate during the build process, providing zero-allocation SIMD DES-ECB audio URL decryption, parallel directory scanning with C++17 `std::filesystem`, and biquad filter DSP calculation. Safe Rust abstractions with documented invariants and `// SAFETY:` comments wrap the C++ FFI. Tauri commands expose IPC to the React 18 / Vite frontend via a drop-in bridge preserving all existing window controls, session management, download pipelines, media session integrations, and auto-updaters while slashing memory by ~85% and binary footprint by ~90%.

**Tech Stack:**
- **Language / Framework:** Rust 1.100+ (2024 edition), Tauri v2.12.5, C++20 (MSVC / Clang)
- **Crates:** `tauri`, `tauri-build`, `tauri-plugin-dialog`, `tauri-plugin-fs`, `tauri-plugin-notification`, `tauri-plugin-shell`, `tauri-plugin-process`, `tauri-plugin-http`, `serde`, `serde_json`, `tokio`, `thiserror`, `tracing`, `tracing-subscriber`, `reqwest`, `cc`
- **Frontend Integration:** React 18, Vite, Tailwind CSS v4, `@tauri-apps/api`

## Global Constraints
- Strictly adhere to `/rust-skills`:
  - `proj-lib-main-split`: Minimal `main.rs`, core logic in `lib.rs`.
  - `unsafe-safety-comment`: Every `unsafe` block must have a `// SAFETY:` comment and every `unsafe fn` must have a `# Safety` doc section.
  - `unsafe-minimize-scope`: Restrict `unsafe` boundaries strictly to FFI boundary calls.
  - `err-thiserror-lib`: Custom typed errors using `thiserror`.
  - `opt-lto-release` & `opt-codegen-units`: Release profile with `opt-level = 3`, `lto = "fat"`, `codegen-units = 1`, `strip = true`, `panic = "abort"`.
  - `mem-zero-copy`: Prefer references (`&str`, `&[u8]`) and avoid unnecessary copies/clones.
- Do NOT touch the backend (`backend/` remains intact as requested).
- Maintain 100% feature parity with the existing desktop application:
  - Custom frameless glassmorphism titlebar (minimize, maximize, close).
  - Persistent desktop session ID storage.
  - Track downloader with `.m4a` and synchronized `.lrc` lyrics output and native desktop notifications.
  - Local music directory scanner with audio metadata resolution.
  - GitHub release auto-updater (checking `NandiVardhan2007/Harmonix-Releases`).
  - Google OAuth / Firebase authentication flow compatibility.

## Review Focus
1. **FFI Safety & Memory Leaks:** C++ allocated strings (`char*`) must be reclaimed via `harmonix_free_string` RAII guard in Rust to prevent memory leaks.
2. **DES Decryption Exactness:** The C++ DES-ECB engine must produce byte-for-byte identical decrypted streaming URLs to the Kotlin `SaavnDes.kt` and JS `crypto-es` implementations for key `"38346591"`.
3. **Platform Windowing & Frameless Controls:** Tauri window must handle maximize/unmaximize state synchronization with the custom React window title bar without visual glitches.
4. **Offline Downloads & Network Redirection:** The Rust download pipeline must handle HTTP 301/302 redirects from CDN endpoints and stream chunks directly to disk with minimal heap footprint.
5. **Release Packaging Parity:** Tauri build must generate `Harmonix-Setup.exe` (NSIS) on Windows and `.AppImage` / `.deb` on Linux.

---

### Task 1: Initialize Tauri v2 and Configure Cargo Dependencies
**Files:**
- Create: `desktop/src-tauri/Cargo.toml`
- Create: `desktop/src-tauri/tauri.conf.json`
- Create: `desktop/src-tauri/build.rs`
- Modify: `desktop/package.json`

- [x] Add `@tauri-apps/cli` and `@tauri-apps/api` to `desktop/package.json`.
- [x] Configure `desktop/src-tauri/Cargo.toml` with release optimization profiles (`opt-level = 3`, `lto = "fat"`, `codegen-units = 1`, `strip = true`, `panic = "abort"`).
- [x] Configure `desktop/src-tauri/tauri.conf.json` with window dimensions (1280x820, min 960x640), frameless styling, and permission configurations for dialog, fs, notification, shell, and http.
- [x] Create `desktop/src-tauri/build.rs` with `tauri_build::build()`.
- [x] Verify `cargo check` runs cleanly inside `desktop/src-tauri`.

---

### Task 2: Implement High-Performance C++ Acceleration Library (`harmonix_accel`)
**Files:**
- Create: `desktop/src-tauri/src/cpp/harmonix_accel.h`
- Create: `desktop/src-tauri/src/cpp/harmonix_accel.cpp`
- Modify: `desktop/src-tauri/build.rs`
- Create: `desktop/src-tauri/src/accel.rs`

- [x] Implement C++20 header `harmonix_accel.h` with `extern "C"` declarations:
  - `harmonix_des_decrypt(const char* encrypted_b64, const char* key, char** out_plain)`
  - `harmonix_scan_directory(const char* dir_path, char** out_json)`
  - `harmonix_calculate_biquad(int filter_type, double freq, double sample_rate, double q, double gain_db, double* out_coeffs)`
  - `harmonix_free_string(char* ptr)`
- [x] Implement `harmonix_accel.cpp` with:
  - High-performance bitwise DES-ECB decryption and Base64 decode.
  - Multi-threaded parallel file crawler using `std::filesystem` and string matching for `.mp3`, `.m4a`, `.aac`, `.flac`, `.wav`, `.ogg`.
  - SIMD-friendly biquad coefficient calculations (Peaking, LowShelf, HighShelf).
- [x] Update `desktop/src-tauri/build.rs` to compile `harmonix_accel.cpp` with `cc::Build::new().cpp(true).flag_if_supported("/std:c++20").flag_if_supported("-std=c++20").compile("harmonix_accel")`.
- [x] Implement Rust RAII wrapper `src/accel.rs` with `// SAFETY:` comments and tests verifying byte-for-byte decryption of test vectors.

---

### Task 3: Implement Rust Desktop Commands & Core Modules
**Files:**
- Create: `desktop/src-tauri/src/error.rs`
- Create: `desktop/src-tauri/src/commands/mod.rs`
- Create: `desktop/src-tauri/src/commands/window.rs`
- Create: `desktop/src-tauri/src/commands/auth.rs`
- Create: `desktop/src-tauri/src/commands/download.rs`
- Create: `desktop/src-tauri/src/commands/local.rs`
- Create: `desktop/src-tauri/src/commands/update.rs`
- Create: `desktop/src-tauri/src/commands/crypto.rs`
- Create: `desktop/src-tauri/src/lib.rs`
- Create: `desktop/src-tauri/src/main.rs`

- [x] Implement `error.rs` using `thiserror` (`err-thiserror-lib`).
- [x] Implement `window.rs` for frameless window control (`minimize`, `maximize`, `close`, `is_maximized`).
- [x] Implement `auth.rs` for persistent UUID / session ID handling in app data directory.
- [x] Implement `download.rs` for streaming audio track download with redirect resolution, lyric file writing, and native notifications.
- [x] Implement `local.rs` calling the C++ directory scanner and returning structured track lists.
- [x] Implement `crypto.rs` calling the C++ DES-ECB engine for fast URL resolution.
- [x] Implement `update.rs` for querying `NandiVardhan2007/Harmonix-Releases`, downloading setup binaries with progress events, and executing in-place upgrades.
- [x] Wire all modules in `lib.rs` and `main.rs` per `proj-lib-main-split`.

---

### Task 4: Create Frontend Desktop Bridge & Connect Native Rust/C++ Engine
**Files:**
- Create: `desktop/src/services/desktopBridge.js`
- Modify: `desktop/src/services/saavn.js`
- Modify: `desktop/src/screens/HomeScreen.jsx` or relevant components
- Modify: `desktop/src/components/TitleBar.jsx` or custom title bar

- [x] Implement `desktop/src/services/desktopBridge.js` that checks for `window.__TAURI_INTERNALS__` and routes all `harmonixDesktop` APIs (`minimize`, `maximize`, `downloadTrack`, `scanLocalDirectory`, `checkForUpdates`, etc.) to Tauri's `invoke()`.
- [x] Expose `window.harmonixDesktop` seamlessly so the existing React components require zero breaking changes.
- [x] Update `desktop/src/services/saavn.js` to prioritize the native Rust+C++ DES decryption engine when running on desktop.
- [x] Integrate maximize/unmaximize event listener with Tauri's window event system.

---

### Task 5: Testing, Benchmarking & Build Verification
**Files:**
- Test: `desktop/src-tauri/tests/crypto_tests.rs`
- Test: `desktop/src-tauri/tests/local_scan_tests.rs`
- Modify: `desktop/package.json`
- Modify: `package.json` (root)

- [x] Run `cargo test` in `desktop/src-tauri` to verify crypto decryption accuracy and C++ FFI bindings.
- [x] Benchmark DES decryption: C++ acceleration vs JavaScript `crypto-es` (target: >10x speedup).
- [x] Verify Vite build with `npm run build` inside `desktop/`.
- [x] Verify full Tauri compilation with `cargo check` and `tauri build --debug` or `cargo build`.
- [x] Update root scripts in `package.json` to include `desktop:tauri:dev` and `desktop:tauri:build`.
- [x] Document the architecture and performance gains in `desktop/README.md`.
