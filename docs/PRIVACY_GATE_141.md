# Gate 7 — 0.1.141-alpha privacy evidence (open)

Static review of [MainActivity.java](../app/src/main/java/org/itsecq/android/MainActivity.java) and [manifest](../app/src/main/AndroidManifest.xml) at 20d762d82791c5e5683df77fd267cf0b97139180. No account, traffic observation or physical-device testing. This supplements the [technical notice](PRIVACY_NOTICE.md), not a public policy.

- **Offline-capable is not offline-only.** MainActivity.onStart (3577) starts public refresh outside the demo. The normal launcher can already have started refresh before opening the demo. Do not promise zero traffic for the entire session.
- **Demo scope.** DemoActivity is not exported. The demo skips construction of the account client, vault and folder archive (3338), takes the separate buildDemo path (3352), skips its own startup refresh and marks its PDF (3531–3534). A DEMO label does not encrypt the PDF or control a chosen document provider.
- **Optional guidance.** Review the guidance consent and provider checks (1773–1779, 1854–1882), local prompt dialog (1919–1926), and draft consent (2907–2918). The draft builder uses language and control titles; this is not evidence about every request. Account sign-in and model listing are distinct from agreeing to generate a draft: settings may load models for an already permitted account (2857).

## Remaining acceptance evidence

1. On a disposable device, offline and signed out, complete a fictional local worksheet, enter and leave the demo and check the original fields. Export a demo PDF to local test storage and inspect the marking. Record OS, build, result and limitations.
2. With authorized test infrastructure only, distinguish normal startup refresh, settings/model listing and draft generation. Check cancellation before drafting and during sign-in, return to the app, sign-out, provider denial and no paid fallback. Use synthetic markers, record only pass/fail, never tokens or request bodies.
3. Independently confirm retention/deletion behavior, approve the notice and verify an owner contact before distribution. No gate is closed by this checkpoint.
