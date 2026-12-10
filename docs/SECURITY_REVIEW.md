# Initial ITSECQ security review — v0.1.53-alpha

Date: 2026-12-10. Baseline dcaffb08da130eb699d07fc348e0a43c29263ba6 (v0.1.52-alpha), successful CI. Method: targeted source inspection, not independent penetration testing, exhaustive MASVS evaluation or a certification. Reference: https://mas.owasp.org/MASVS/ and https://mas.owasp.org/MASTG/. 

## Findings and changes

| ID | Area | Observation | Change / status |
|---|---|---|---|
| SR-01 | STORAGE / PRIVACY | Ordinary worksheet and audit-name fields were not explicitly excluded from autofill; password fields already were. | Explicit autofill exclusion on those field constructors. Device/IME/accessibility testing pending. |
| SR-02 | CODE | Stored/portable audit JSON and optional AI JSON responses did not consistently use the existing bounded decoding path. | Reuse size/depth and object prechecks for worksheet decoding, vault list/replace, AI REST responses, JWT JSON and SSE event JSON. Host regression fixtures added. Not a complete strict RFC parser. |
| SR-03 | NETWORK / CODE | AI event stream bounded each event and output length, but aggregate received text could be much larger. | Limit aggregate decoded event bytes to 8 MiB and check interruption between lines. Read timeout remains; not a hard total wall-clock deadline. |
| SR-04 | AUTH / NETWORK | OAuth revocation endpoint validated HTTPS/host but did not restrict alternate ports or fragments. | Restrict to default HTTPS or port 443, no fragment. Real OAuth flow tests pending. |
| SR-05 | PRIVACY | SECURITY.md described old memory-only alpha storage. | Update policy to describe encrypted storage and unencrypted exports, source-coordinate disclosure and private reporting. |

## Selected control review

- STORAGE / CRYPTO: manifest disables OS backup and cleartext; AuditVault uses noBackupFilesDir, Android Keystore AES-GCM, per-slot AAD; FolderArchive encrypts copies, portable files use password KDF. No runtime or independent crypto validation performed. Sensitive exports, clipboard/IME, backups, key loss and restore interruption remain test targets.
- AUTH: inspected ChatGptClient and AuthReturnActivity: PKCE/state/nonce, loopback listener, signed ID-token validation, encrypted session, time-limited return-only URI. No live provider verification, malicious-intent or concurrent-session tests. Local audit access relies on Android device/app sandbox, not an additional app lock; decide whether device authentication is required before production.
- NETWORK: inspected manifest, ChatGptClient and LocalAi: HTTPS, platform trust, redirect disabled, timeouts. Loopback OAuth uses local HTTP, not remote cleartext. Other clients and pinning, certificate failure and proxy/DNS scenarios need further review. No blanket pinning of third-party endpoints proposed.
- PLATFORM: manifest requests INTERNET and ACCESS_NETWORK_STATE only; launcher and return-only callback exported. Main activity sets FLAG_SECURE; dialogs and Android lifecycle need dynamic inspection. No assertion that all sensitive content is protected against capture, accessibility or third-party keyboards.
- CODE: existing source quality tests; new bounded local JSON test. Review remaining import parsers, malformed/oversize input and memory limits. No dependency vulnerability scan or SBOM attestation performed.
- RESILIENCE: debug APK is not a production release; signing and distribution policy pending.
- PRIVACY: inspect generic AI prompts and explicit export flows; confirm no company-specific input sent unintentionally, and review logs/network traffic in a test environment.

## Required follow-up before beta/stable
1. Static dependency and source inventory, secret scanning and review of remaining network/import code.
2. Android device/emulator tests for data storage, export, backup restoration, external intents, TLS failures, consent, keyboard/autofill, screen capture, lifecycle and recovery.
3. Review authentication session expiration/cancellation, app access control, optional AI endpoint trust and provider compatibility. 
4. Record test evidence against exact commit; address blocking findings, then independent security review and signed release candidate.

No claim of MASVS conformance. All findings have source-level status only until executed tests are recorded.


Follow-up v0.1.54-alpha: selected repository and resolved Maven dependency checks added in [security automation](SECURITY_AUTOMATION.md). Scope remains limited; findings require review.
