# Enterprise infrastructure audit

ITSECQ v0.1.3-alpha expands the worksheet to 12 inventory categories and 30 original manual controls. All ten locales share the same ordering. Scope and authorization are documented locally; the separate domain check is the only automated infrastructure test in this version. No automatic discovery, port scanning, credentialed access, vulnerability validation or independent evidence verification is implemented.

## Method
1. Establish written permission, sites, systems, exclusions and contacts.
2. Inventory hardware, software, networks, cloud services and data flows.
3. Collect dated, authorized, sanitized evidence for each applicable control; distinguish unknown, absent and out of scope.
4. Evaluate evidence and record findings, severity, impact, owner, mitigation and retest. A self-reported status or AI suggestion is not verification. The current worksheet reports counts only, not a security rating.
5. For future releases, ingest sanitized read-only exports from administrator-approved inventory, vulnerability management, endpoint, cloud and monitoring tools; associate evidence to individual assets and retain provenance. Keep data local by default, redact before optional AI processing, and require review.
6. Plan remediation and validate fixes with authorized technical tests. Never declare a company secure solely from its public website.

## Reference frameworks
- NIST CSF 2.0: https://www.nist.gov/cyberframework
- CIS Controls v8.1: https://www.cisecurity.org/controls/cis-controls-list

The worksheet is inspired by the themes of these frameworks; it is not an official implementation, certification or complete mapping.

## Remaining development
Per-asset records with versions, asset owner and criticality; secure persistent storage; evidence imports; authorized internal collectors; risk register and remediation tracking; report generation; independent technical validation. The current app keeps inventory/notes in memory, and exports by explicit share. Do not enter credentials or customer records.

## v0.1.4-alpha
Adds local bounded JSON/SARIF evidence import, source hash, review status and auditor-assigned priority. This partially implements evidence ingestion; per-asset correlation, persistent storage, collectors and remediation tracking remain future work. See EVIDENCE_IMPORT.md.

## v0.1.5-alpha
Manual individual asset records, scoped finding-to-asset links and remediation tracking are implemented. Exact asset identifier matches are suggestions only and require Apply. No automatic CVE matching or validation, no live internal checks, and no persistent database. Replacing/clearing the imported batch removes its remediation notes; export first. Records survive configuration changes only. See TEST_PLAN.md.
