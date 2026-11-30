# Pre-release verification
- Build with JDK 17, Gradle 8.9, Android SDK 35; run gradle :app:lintDebug :app:assembleDebug.
- Test API 26, 29, 30 and 35+; gestures, three-button navigation, keyboard, cutout, large text and TalkBack.
- Test all 10 locales, RTL Arabic and unsupported locale fallback. Obtain native-speaker review.
- Use only controlled test hosts. Verify authorization, domain changes, redirects, TLS failures, timeouts, empty headers and invalid hostnames.
- Verify manual control statuses and counts, cancellation of share, no accidental screenshot capture, and worksheet reset on rotation. No real client data.
- After approval, test local video playback, localization, captions and audio descriptions.
