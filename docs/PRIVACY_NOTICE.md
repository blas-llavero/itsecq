# ITSECQ technical privacy and data-handling notice

Status: pre-release technical documentation, 2026-12-12. This describes the current documented design, not an independent privacy audit, legal compliance declaration or production privacy policy. Use only synthetic, non-production data during alpha.

| Operation | Data and destination | Control / limitation |
|---|---|---|
| Open app or refresh feeds | When Android reports a validated connection, requests to public CISA KEV, FIRST EPSS, Microsoft, Ubuntu and Debian sources. Ordinary connection metadata is visible to those services. | No company, audit notes, inventory list or candidate CVE IDs needed for startup refresh. Volatile feed cache. |
| HTTPS check | A HEAD request to the exact authorized domain. Destination sees network metadata. | Explicit domain authorization; no redirect following. |
| Network inventory and announced services | Local link configuration; optional DNS-SD queries on the authorized network. | Passive configuration is not host discovery; DNS-SD sends local discovery requests and requires selection. |
| Vulnerability and version lookups | Selected public package/version coordinates or CPE sent to OSV, NVD and supported package registries. | Explicit review and consent; avoid private package names and identifiers. Public source terms apply. |
| Local collector | Inventory transfer from the explicitly paired collector on a private network using TLS and one-use pairing. | Preview before import; no silent recurring synchronization. |
| Saved audit | Local encrypted worksheet in Android app storage using device Keystore keys. | Save explicitly; authorization flags are not restored. Device access and app sandbox are part of the trust model. |
| Export | Encrypted device-bound copies or password-encrypted portable backups; PDF and shared text reports are unencrypted. | User selects destination; document providers and recipient apps may sync or retain independently. |
| Optional Ollama | Generic guidance prompt and language to the configured HTTPS server controlled by the user or enterprise. | No full worksheet by design; verify server, logs, model and network configuration. No hosted fallback. |
| Optional ChatGPT | Account authorization with provider, model requests and generic guidance prompts. | Optional proprietary service with its own terms, account/session handling and usage limits. Core audit does not require it. No full worksheet by design; do not include sensitive data. |

No analytics or advertising integration is described by the current design; this is not a proof of absence of all outbound traffic. The manifest declares INTERNET and ACCESS_NETWORK_STATE. Startup refresh is automatic, so an alpha installation is not an offline-only app. See FEED_REFRESH.md, LOCAL_AI.md, USER_MANUAL.md, SECURITY_REVIEW.md and individual feature documentation for scope and limits.

## Retention and deletion

Unsaved worksheet changes and live results may be lost when the process ends. A saved audit remains until deleted; deleting it removes its local slot/key but does not delete copies, reports or files already sent elsewhere. Device-bound archives need their original Keystore key; uninstall or key loss may make them unrecoverable. Portable backups require the password, with no password recovery. Whole-vault import adds new slots and does not overwrite existing ones. ChatGPT sign-out attempts provider refresh-token revocation and removes local access/refresh tokens on successful local storage, and disables in-memory authenticated use if saving the reduced registration fails, with best-effort removal of the encrypted session and its key in that failure case, but normally retains registration metadata (client ID, subject, email) for reauthorization. Remote revocation can fail; sign-out does not delete external provider records. Browser return links only restore the app UI and do not authenticate a session; pending return permission is cleared on cancellation, a new sign-in or sign-out. Use the provider's own controls for those records.

## Safe use

Do not enter passwords, access tokens, private keys, client records or unnecessary personal data. Review scope, evidence, recipients and source queries before proceeding. Keep exported data and passwords separately protected. Do not treat generated guidance, missing advisories or audit status declarations as verified security findings or legal compliance.

## Before public beta or stable distribution

Confirm actual network behavior (including failure/offline cases), storage and deletion behavior, all optional integrations, third-party terms and the operator/contact information appropriate to the release. Review privacy obligations for the intended distribution jurisdictions and enterprise deployment; do not invent a controller identity or legal basis. The project's owner must approve the public notice and contact channel. Report vulnerabilities through SECURITY.md using synthetic evidence. This notice does not replace organization-specific authorization, retention or incident procedures.
