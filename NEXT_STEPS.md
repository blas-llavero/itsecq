# Execution queue

1. Fetch main and inspect the latest exact-SHA runs. Fix build or test failures first. Record completed evidence and artifact checksum at the next checkpoint. Avoid another build solely to repeat an unchanged status.
2. Verify the 0.1.90 reconnect policy and exact beta candidate SHA. Inspect every API for smoke success and retain network-present results as distinct from offline evidence.
3. Add an isolated document-provider fixture for truncation, revoked access and retry. Keep it private to the disposable Android test package.
4. Review remaining privacy, source provenance and acceptance evidence. Verify physical device and accessibility behavior separately. Keep release signing under owner control.
5. Exercise actual provider grants and cancellation on devices. Reinstall and committed restart passed on API 35 in 0.1.87. Termination during a write and failure on physical storage are separate cases.
6. Prepare release integrity and acceptance checks. Track remaining evidence in ROADMAP.md and docs/RELEASE_RECORD.md. Leave device access, independent review, private signing and publication approval to their authorized owners. Continue independent work.

If another run is actively validating the same change, inspect it and avoid duplicate writes. If only external evidence remains, document the specific blocker and wait for new evidence.
