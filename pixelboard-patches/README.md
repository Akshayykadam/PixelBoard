# 🎹 PixelBoard Patch Source

<div align="center">

[![Build](https://img.shields.io/badge/Build-Passing-brightgreen?style=flat-square)](https://github.com/Akshayykadam/PixelBoard)
[![Version](https://img.shields.io/badge/Patch%20Version-1.4.1-blue?style=flat-square)](https://github.com/Akshayykadam/PixelBoard/releases/tag/1.4.1)
[![Target](https://img.shields.io/badge/Gboard-v18.8.3_Release-orange?style=flat-square&logo=google)](https://github.com/Akshayykadam/PixelBoard)
[![Author](https://img.shields.io/badge/Author-Akshay%20Kadam-9cf?style=flat-square&logo=github)](https://github.com/Akshayykadam)

**PixelBoard Patch Source for Gboard**

---

### 📥 Looking for the Ready-to-Install APK?

**You don't need to build from source unless you want to customize patches:**

<p>
  <a href="https://github.com/Akshayykadam/PixelBoard/releases/download/1.4.1/PixelBoard-1.4.1.apk">
    <img src="https://img.shields.io/badge/📥_Download_Stable_APK-v1.4.1_(83_MB)-00C853?style=for-the-badge&logo=android&logoColor=white" height="40" alt="Download PixelBoard Stable APK"/>
  </a>
  &nbsp;&nbsp;
  <a href="https://www.apkmirror.com/apk/google-inc/gboard/gboard-the-google-keyboard-18-8-3-1022711984-release/gboard-the-google-keyboard-18-8-3-1022711984-release-arm64-v8a-android-apk-download/">
    <img src="https://img.shields.io/badge/🌐_Stock_Base_APK-APKMirror_(v18.8.3)-FF6F00?style=for-the-badge&logo=google&logoColor=white" height="40" alt="Download stock Gboard 18.8.3 arm64-v8a from APKMirror"/>
  </a>
  &nbsp;&nbsp;
  <a href="https://github.com/Akshayykadam/PixelBoard/releases/download/1.4.1/patches-1.4.1.mpp">
    <img src="https://img.shields.io/badge/📦_Download_Patch_Bundle-patches--1.4.1.mpp_(2.1_MB)-2979FF?style=for-the-badge&logo=android&logoColor=white" height="40" alt="Download PixelBoard Patch Bundle"/>
  </a>
</p>

[**⬇️ Direct Download Stable APK (v1.4.1)**](https://github.com/Akshayykadam/PixelBoard/releases/download/1.4.1/PixelBoard-1.4.1.apk) • [**🌐 Stock Gboard 18.8.3 (APKMirror)**](https://www.apkmirror.com/apk/google-inc/gboard/gboard-the-google-keyboard-18-8-3-1022711984-release/gboard-the-google-keyboard-18-8-3-1022711984-release-arm64-v8a-android-apk-download/) • [**📦 Patch Bundle (.mpp)**](https://github.com/Akshayykadam/PixelBoard/raw/main/patches/PixelBoard.mpp) • [**📦 Versioned Patch (v1.4.1)**](https://github.com/Akshayykadam/PixelBoard/releases/download/1.4.1/patches-1.4.1.mpp) • [**📦 Release Page**](https://github.com/Akshayykadam/PixelBoard/releases/tag/1.4.1)

| File | Size | SHA-256 |
| :--- | :--- | :--- |
| `PixelBoard-1.4.1.apk` | `83 MB` | `5a03a7bd506bafe01cfad18323767328472194a22279f4428540c364f2a6619d` |
| `patches-1.4.1.mpp` | `2.1 MB` | `b38e919a4430ebd4e47b04c694817ffffe1314f7fe91062fe8a4fc17aa425026` |

---

</div>

## Overview

This repository contains the patch definitions and extension bytecode for **PixelBoard**, specifically configured for:
- **Gemini Rambler Voice Dictation**: Speech cleanup, sentence restructuring, auto-punctuation, Gboard 18.5.3/18.4.1 obfuscated selector hooks, standalone out-of-the-box initialization (`enable_jetson = true`), and idle battery drain fix.
- **In-Line AI Writing Assistant**: Proofread, rewrite with tone selection (Professional, Casual, Concise, Emotive), smart editing, and Android 16 Quick Insert crash safeguard.
- **Modern Spell Checker Suggestion Chips & Grammar Checking**: Enforces Android 12+ inline spellcheck suggestion chips and add-to-dictionary UI on all devices (`GboardSpellCheckerChipsPatch`).
- **Scan Text / Camera OCR & Floating Screenshot Banner**: Direct optical character recognition camera tool and floating screenshot suggestion chips with permissions.
- **Emoji Palette V2 & Super Insert Hub**: Dedicated recent/frequent tabs, rich multi-view super insert, and in-line Smart Compose ghost autocompletion.
- **Stable AI Writing Assistant**: Proofread and tone rewrite without unwanted experimental prompt bars, ensuring reliable Google server-backed generation.
- **Device-Gated Backend Selector**: Selectable inference engine (`GBOARD_SERVER`, `PRIVATE_INFERENCE_AICORE`, `PRIVATE_INFERENCE_ASTREA`) on supported Pixel devices.
- **Material 3 Expressive & Theme-Matched UI**: Expressive look enables Belka rounded keycaps, clean rounded top corners, sunburst toolbar buttons, floating voice buttons, and clipboard surfaces automatically styled to match the active keyboard theme without extra key bounce or exposed top margin gaps.
- **Restored Emoji Size Slider, Frequent Emojis & Vibrant Candidate Emojis**: Restores missing emoji scale slider setting, restores frequently used emoji sorting, and ensures 100% opacity for candidate emojis (#26).
- **Unlimited Google Translate Input & Unlimited Undo**: Removes the built-in translator character cap and removes history caps from the undo stack.
- **Extended Clipboard History Retention**: Break free from the stock 24-hour limit! Save copied items for 1 hour, 24 hours, 7 days, 30 days, or permanently (Never), integrated into Gboard preferences and PixelBoard Settings with crash-free value migration.
- **Verbatim Voice Dictation & Text Preservation**: Fixed speech dictation in Rambler mode committing spoken prompts verbatim and preserving existing field text and diacritics (such as Vietnamese) when dictating or stopping the mic.
- **Clipboard History Sync**: Foreground clipboard sync fix for Samsung One UI & Vivo devices (#17).
- **Multilingual UI & Bloatware Removal**: Fully translated Advanced Settings across 20+ locales with promotional clutter removed and native Personal Dictionary & Physical Keyboard preferences preserved (#91, #94).
- **Complete Arabic (ar) Localization**: Full Arabic translation for Advanced Settings and AI features (#53).
- **Standalone Installation**: PixelBoard uses its own package ID and signing certificate so it can coexist with stock Gboard.
- **TalkBack & Screen Reader Accessibility**: Settings rows read as single controls with correct role and state, focus preserved across screen rebuilds, heading navigation, spoken warnings, and restart announcements (#65, #66, #67).

- **App Label**: `PixelBoard`
- **Package ID**: `com.akshaykadam.pixelboard`
- **Target App**: Google Keyboard (Gboard), including `18.6.3.1002251336-release-arm64-v8a`, `18.6.10.1002251336-release-arm64-v8a`, and `18.8.3.1022711984-release-arm64-v8a`.

> [!IMPORTANT]
> **Gboard 18.6.10 and 18.8.3** use Package Rename, AI Writing Tools, and Advanced Voice Typing. `signing_certificate_sha256` is optional in Morphe Manager (leave blank for on-device signing), while `build.sh` supplies the PixelBoard release certificate’s SHA-256 digest automatically.

> [!NOTE]
> **Google Pixel Device Requirement**: New features (**Writing Tools V2** and **On-Device AICore / Astrea inference**) are available **only on Google Pixel devices**. Core Rambler Voice Typing, spell checker chips, OCR, and AI writing tools work across all Android devices.

---

## Compilation

Build the Android patch bundle (`.mpp`):
```bash
./gradlew :patches:buildAndroid
```

The compiled patch bundle will be located at:
```text
patches/build/libs/patches-1.4.1.mpp
```

Run tests to verify all patch contracts and bytecode transformations:
```bash
./gradlew test
```

---

## Author & Maintainer

**Akshay Kadam**
- GitHub: [@Akshayykadam](https://github.com/Akshayykadam)
- Repository: [PixelBoard](https://github.com/Akshayykadam/PixelBoard)

---

## Credits & Upstream Acknowledgements

- **Release Signing & Security Hardening**: Responsibly disclosed by Sergei Khvostov ([@Servideus](https://github.com/Servideus)), leading to keystore rotation, build script hardening, and component export restrictions ([#283](https://github.com/Akshayykadam/PixelBoard/issues/283)).
- **Screen Rotation Grace Period for Rambler Dictation**: Diagnosed and resolved by Francisco Valentim Castilho ([@franciscovalentim](https://github.com/franciscovalentim)) to keep Rambler voice dictation alive across display orientation changes ([#146](https://github.com/Akshayykadam/PixelBoard/issues/146), [#165](https://github.com/Akshayykadam/PixelBoard/pull/165)).
- **Material 3 Expressive Keyboard Look & Motion**: Designed and contributed by Brantley-Wyche ([@Brantley-Wyche](https://github.com/Brantley-Wyche)) — bringing top rounded corners, animated toolbar container shapes, spring key/panel motion, and the Expressive look setting ([#133](https://github.com/Akshayykadam/PixelBoard/issues/133), [#150](https://github.com/Akshayykadam/PixelBoard/pull/150)).
- **Original Gboard Patches**: Developed by Jason Wu ([@jasonwu1994](https://github.com/jasonwu1994)).
- **Rambler Voice Toolbar Minimize & TalkBack Labels**: Contributed by AnhDuck ([@AnhDuck](https://github.com/AnhDuck)) to restore the voice toolbar minimize action and label voice keys for TalkBack ([#108](https://github.com/Akshayykadam/PixelBoard/pull/108)).
- **Personal Dictionary & Settings Key Resolution**: Diagnosed and resolved by Akash Mahedy ([@akashmahedy](https://github.com/akashmahedy)) to preserve native Personal Dictionary and Physical Keyboard settings across shifting Gboard base resource IDs ([#91](https://github.com/Akshayykadam/PixelBoard/issues/91), [#94](https://github.com/Akshayykadam/PixelBoard/pull/94)).
- **Rambler ASR Lifecycle Optimization**: Discovered and benchmarked by Paolo Del Casale ([@PaoloDelCasale](https://github.com/PaoloDelCasale)).
- **TalkBack & Screen Reader Accessibility**: Settings row semantics, focus restoration, headings, and spoken feedback contributed by Animesh Ahilya ([@animeshahilya](https://github.com/animeshahilya)) ([#65](https://github.com/Akshayykadam/PixelBoard/pull/65), [#66](https://github.com/Akshayykadam/PixelBoard/pull/66), [#67](https://github.com/Akshayykadam/PixelBoard/pull/67)).
- **Arabic Localization**: Complete Arabic (`ar`) translations for all settings and AI features contributed by AbdulAziz Hatem ([@AbdulAziz-Hatem](https://github.com/AbdulAziz-Hatem)) ([#53](https://github.com/Akshayykadam/PixelBoard/pull/53)).
- **Inline Autofill & Password Manager Support**: Investigated and resolved by Alin Cornel ([@alincornel](https://github.com/alincornel)) for renamed package coexistence ([#24](https://github.com/Akshayykadam/PixelBoard/pull/24)).
- **Patch Tooling & Runtime Framework**: PixelBoard Patch Engine / Open-Source Patcher Toolchain.
- **License**: GNU General Public License v3.0 ([LICENSE](../LICENSE)).
