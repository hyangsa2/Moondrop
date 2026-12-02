# Moondrop

**A fast, modern Minecraft: Java Edition launcher and client, built for PvP.**

Moondrop is a non-commercial, early-stage project. It pairs a lightweight launcher written in Rust with an in-game client that adds PvP quality-of-life features, such as a customizable HUD and performance improvements. The first supported game version is **1.16.1**.

> **Status:** Early development. The launcher can already download, verify, and launch vanilla 1.16.1. Microsoft account sign-in is in progress.

---

## Goals

- **Fast and lightweight:** A native Rust launcher with a small footprint. Downloads run in parallel and are verified, and files you already have are never downloaded again.
- **PvP-focused:** HUD elements (keystrokes, CPS, armor, potion effects), visual tweaks, and fewer frame-time hitches.
- **Fair play:** Moondrop will **never** include cheats or anything that gives an unfair advantage. That means no reach, aim assist, auto-clicking, or X-ray. Features that some servers disallow can be turned off per server.
- **Safe by design:** Signed updates, verified downloads, and no credentials leaving your machine.

## How it works

```
Moondrop Launcher (Rust)
 ├─ Sign in with your Microsoft account
 ├─ Download the game files directly from Mojang's official servers
 ├─ Verify every file (SHA-1)
 └─ Launch the game, with the Moondrop client loaded on top
```

- **No redistribution of Minecraft:** All game files (client, libraries, assets, Java runtime) are downloaded from Mojang's official servers onto the player's own device. This repository and Moondrop releases contain none of them.
- **You must own the game:** Moondrop checks that the signed-in account owns Minecraft: Java Edition before launching online.

## Microsoft account and privacy

Moondrop uses the official Microsoft sign-in flow to let players launch Minecraft with their own account.

- **How sign-in works:** OAuth 2.0 as a **public client** (Authorization Code with PKCE, or Device Code flow). The app contains no client secret.
- **What Moondrop calls:** Only the standard endpoints required to launch the game: Microsoft sign-in, Xbox Live / XSTS authentication, Minecraft `login_with_xbox`, the entitlements (game ownership) check, and the player profile.
- **Where your tokens live:** Tokens are stored **only on your device**, in the operating system's secure credential store (Windows Credential Manager, macOS Keychain, or Linux Secret Service).
- **No data collection:** Tokens and account data are **never** sent to Moondrop servers or any third party. Moondrop does not collect analytics.

## Project layout

```
moondrop/
├─ launcher/          Rust launcher (Cargo workspace)
│  └─ crates/
│     ├─ md-core/     Core logic: metadata, install, Java runtime, launch
│     └─ md-cli/      Developer CLI (`md`)
├─ client/            In-game client and loader (planned)
└─ docs/              Design notes
```

## Roadmap

- [x] Download, verify, and launch vanilla 1.16.1
- [x] Automatic Java runtime setup
- [x] Log4Shell mitigation (patched logging configuration)
- [ ] Microsoft account sign-in
- [ ] Launcher UI (Tauri)
- [ ] In-game client: module system, HUD, and HUD editor
- [ ] PvP quality-of-life modules
- [ ] Signed auto-updates and installer

## Building (developers)

Requirements: Rust (stable) and, on Windows, the Visual Studio C++ Build Tools.

```powershell
cd launcher
cargo run --release -p md-cli -- versions
cargo run --release -p md-cli -- launch 1.16.1 --offline Steve
```

Game data is stored in `%LOCALAPPDATA%\moondrop` by default. Use `--home` or `MOONDROP_HOME` to change it.

## Disclaimer

Moondrop is not an official Minecraft product. It is not approved by or associated with Mojang or Microsoft. "Minecraft" is a trademark of Mojang Synergies AB.
