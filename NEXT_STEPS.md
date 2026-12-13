# Execution queue

1. Fetch main and inspect the latest exact-SHA runs. Fix build or test failures first. Record completed evidence and artifact checksum at the next checkpoint. Avoid another build solely to repeat an unchanged status.
2. Check the offline marker in 0.1.88 and verify provider stream tests. Test returning from offline in the foreground. Keep API 26 network-permitted coverage distinct.
3. Extend activity recreation, settings persistence, locale parity and accessibility checks. Verify cancellation and consent behavior after lifecycle changes.
4. Prepare a read-only signed package verifier and negative fixtures. Keep owner signing separate from CI. Review privacy, distribution metadata and stale documentation.
5. Exercise actual provider grants and cancellation on devices. Reinstall and committed restart passed on API 35 in 0.1.87. Termination during a write and failure on physical storage are separate cases.
6. Prepare release integrity and acceptance checks. Track remaining evidence in ROADMAP.md and docs/RELEASE_RECORD.md. Leave device access, independent review, private signing and publication approval to their authorized owners. Continue independent work.

If another run is actively validating the same change, inspect it and avoid duplicate writes. If only external evidence remains, document the specific blocker and wait for new evidence.
