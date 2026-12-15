# ITSECQ 0.1.127-alpha — report candidate evidence

Source: `862fcf251262deeabf0e3b72a6ff00e95fbc46d7`. **NOT APPROVED.** All ten [acceptance gates](RELEASE_RECORD.md) remain pending. These Android 14 checks used isolated components and synthetic data, not a build of this combined candidate.

| [Roadmap](../ROADMAP.md) gate | Supporting evidence | Still needed |
|---|---|---|
| 5 · Interaction | [PDF](https://github.com/blas-llavero/itsecq/actions/runs/49420483598): five line-ending variants in each text direction produced three pages without a trailing blank. [Chart](https://github.com/blas-llavero/itsecq/actions/runs/49457616462): each count occurred once in the accessibility tree. | Integrated export and reopening, real TalkBack and large text, locale and lifecycle checks, full interaction plan. |
| 6 · Recovery | [Archive](https://github.com/blas-llavero/itsecq/actions/runs/49439876353): test provider truncated or interrupted a write; prior copies and index survived, retry replaced only the selected entry. | Process termination, restart, external provider denial, portable restore, key loss and preference isolation. |

**Next offline check:** in a disposable profile, save two fictional entries. Interrupt replacement of one, restart the app and reopen both before retrying. Compare the index and file hashes before and after retry. Confirm authorization is never restored.

Gates 1–2 require same-source CI and beta evidence. Gates 3–4 need a verified signed package and physical installation, upgrade and recovery tests. Gates 7–10 require privacy, independent review, rights clearance and explicit maintainer approval and signing. This note does not replace the release record.
