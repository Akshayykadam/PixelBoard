# PixelBoard 1.4.2

The signed arm64 APK uses Gboard 18.8.3.1022711984. The Morphe patch bundle and the in-app PixelBoard version are both 1.4.2.

- Search and browse emoji using Google’s expandable search field and category strip.
- Use inverted top corners with a softer shadow while typing and a clean edge when the toolbar menu opens.
- Preview translated clipboard text and insert it into the active editor.
- Use translucent custom keyboard themes.
- Hide the PixelBoard launcher icon without leaving an Android App info shortcut in its place.
- Preserve the clipboard suggestion setting across keyboard restarts (#322).
- Protect surrounding draft text and prevent Rambler from repeating existing text across dictation sessions (#263, #313, #317).
- Preserve punctuation and translation commands during Rambler dictation, and request Cyrillic script for Russian dictation (#307, #310, #311).
- Update clipboard sync to support version-bound observer registration.
- Validate the current release signer on startup when upgrading with a signing-key rotation lineage.

The APK and patch bundle checksums are in `SHA256SUMS.txt`. Release verification is recorded in `verification-report.json`.
