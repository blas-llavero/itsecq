# Security policy

ITSECQ is pre-release audit software. Use only on explicitly authorized systems and with non-production test data until validation is complete. Do not enter credentials, keys, personal information or customer records into worksheets or notes. Saved audits use Android Keystore-backed AES-GCM; password-encrypted portable backups are available. PDF and shared text exports are not encrypted; external document providers may synchronize files independently. The optional AI features send generic guidance requests, not complete worksheets by design. Review destinations and consent before using them. Public vulnerability queries may disclose selected public software coordinates to their sources.

Report suspected issues privately using a mutually agreed contact channel (or GitHub private vulnerability reporting if enabled). Include version, affected component and reproduction using synthetic data; do not publish customer evidence, access tokens or passwords. No security certification or guarantee of vulnerability absence. See [initial review](docs/SECURITY_REVIEW.md) and [release gates](docs/RELEASE_READINESS.md).

See the [technical privacy and data-handling notice](docs/PRIVACY_NOTICE.md) and [release signing and distribution procedure](docs/RELEASE_DISTRIBUTION.md). Do not share signing keys or passwords in vulnerability reports or chats.
