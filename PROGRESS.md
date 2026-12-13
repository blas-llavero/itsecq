# ITSECQ progress

[Earlier checkpoints](docs/PROGRESS.md) · [Roadmap](ROADMAP.md) · [Next steps](NEXT_STEPS.md)

## 2026-12-13 · v0.1.87-alpha · versionCode 88

Added root continuity files and an API 35 synthetic uninstall and reinstall check. Validate the new candidate in Actions before counting either automated release gate. The fixture checks the encrypted storage path. It does not exercise a real document provider or a production upgrade.

## Verified baseline · v0.1.86-alpha · versionCode 87

Commit 380df63b2ced97a8dbabc3473e460ccbdd35fec1 passed [build](https://github.com/blas-llavero/itsecq/actions/runs/49141478474), [compatibility](https://github.com/blas-llavero/itsecq/actions/runs/49141478486) and [final beta evidence](https://github.com/blas-llavero/itsecq/actions/runs/49143207166). Debug APK SHA-256 was 96638a56da9b85df48e1058f4310a825619977d7bb30c4cfef7f2448c68e1807. Two of ten release gates verified for this baseline. No release approval.
