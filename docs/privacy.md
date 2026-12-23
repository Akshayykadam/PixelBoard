# Privacy and upgrade notes

These source changes are relative to [PixelBoard 1.4.2](https://github.com/Akshayykadam/PixelBoard/releases/tag/1.4.2).
The downloadable 1.4.2 APK and prebuilt patch bundles do not include them.

## What changes

| Area | 1.4.2 | With these changes |
| --- | --- | --- |
| Writing Tools | Setup can fill in missing consent history, opt-in and screen context preferences. | Gboard controls consent. The extension leaves these preferences unset until Gboard writes them. It also leaves the age eligibility and context flags alone. |
| Saved choices | Reading settings can reset a private backend. Opening Advanced settings can re-enable Writing Tools and voice features during migration. | Existing supported backend values and disabled toggles survive initialization. Writing Tools leaves Gboard’s host values unchanged while disabled, when private processing is selected, or before an application context is available. The default backend for a new installation is still the Gboard server. |
| Personalization | The extension enables the spelling training cache and several learning and history flags. | Gboard decides the values of those flags. Other prediction changes remain. |
| Clipboard | The patch requests clipboard and screenshot defaults and extends unpinned history to 24 hours. | Stock clipboard preferences apply. The unpinned retention fallback is one hour. Pinned clips and saved durations are unchanged. |
| Translate | Opening Translate can load an eligible clip into an empty editor. | Tap **Use clipboard** to read a clip. **Insert** is a separate action. Treat translation as potentially online even before insertion. |
| Updates | The updater selects the first APK asset and asks Android to open the download. | The updater checks the repository URL and versioned filename, then compares package name and the single current signer with the installed app. Android still verifies the installation. |

## What to check after upgrading

An existing opt-in has no reliable marker that distinguishes an earlier automatic default from a user choice. These changes preserve saved values. Review Writing Tools and screen context, screenshot suggestions, clipboard history and retention. Clear old clips separately if needed. A previously overwritten backend choice cannot be recovered from the new default. The settings screen does not offer a backend picker.

Voice typing and Writing Tools are separate features. Dictation can use surrounding draft text for editing. The backend preference alone does not establish where speech or text is processed. These changes do not remove network access, alter Google's services or guarantee local inference.

## Before publishing a build

Use synthetic text in an isolated Android profile. Check a clean install and an upgrade, including a reboot before the first unlock.

1. Verify that initialization in both storage contexts leaves consent records absent. Decline context, restart and confirm that it stays declined. Confirm that supported features can still show the consent UI.
2. Disable voice and Writing Tools, reopen settings and restart. Check each saved backend without relying on a UI selector. Test an unsupported device and record any fallback.
3. Check the one-hour slider reset, an explicit longer duration and pinned clips. Confirm the screenshot observer respects the stock opt-in and media permission.
4. Open Translate with an unmarked test clip. Verify no clipboard read by the extension before a tap. Check manual typing, sensitive clips, password fields, repeated use, Insert and closing during a pending translation.
5. Check release selection and both installer entry points. Test a valid build, failed download, missing file, wrong package, different signer and a denied installation prompt. Confirm that the system installer can read the DownloadManager URI. A key rotation or new naming scheme requires review.
6. Measure data flows separately for ordinary typing, voice edits, Writing Tools, translation and update checks. Check backup and restore with synthetic entries. Static inspection cannot establish server retention or transmitted payloads.
