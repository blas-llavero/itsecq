# Evidence import (v0.1.4-alpha)
Use Android's document picker to import sanitized evidence from authorized assets. This module is offline: it reads the chosen file, records SHA-256, and never opens URIs contained in the report. The hash identifies the file; it does not prove authenticity. The worksheet retains one imported report in memory only, across configuration changes. Process death clears it. Review and export require the original company and authorized scope. Replacing or clearing the report requires confirmation.

## ITSECQ JSON v1
```json
{"format":"itsecq-evidence-v1","source":"Example authorized configuration review","findings":[{"asset":"TEST-SERVER-01","title":"Backup restoration test overdue","severity":"medium","reference":"Example control record 001"}]}
```
All values are strings. Required: source, asset, title, severity; reference optional. Severity enum: unknown, critical, high, medium, low, informational. No source-specific score is inferred. This is a normalized format; converting other reports is the auditor's responsibility.

## SARIF 2.1.0
Reads runs[].tool.driver.name, results[].ruleId, results[].message.text (or ruleId fallback), results[].level, and the first physical location's artifact URI if available. No external files are resolved. It is a limited importer, not a full SARIF validator. Diagnostic levels are preserved but do not establish security severity; initial auditor priority is unknown. Tools may include sensitive file paths or text; sanitize first. Other SARIF fields, rich message formatting and code snippets are ignored.

## Limitations
256 KiB UTF-8, max 100 findings, nesting limit 24, plain text only; selected strings shortened and control/format characters replaced. One report at a time; no automatic deduplication or correlation. Source severity is distinguished from editable auditor priority and review state. Review states are human assertions, not independent technical validation. No scan, exploitation, credential access, automatic remediation, CVSS computation or risk score. Reports may contain confidential information; review before sharing. No upload to AI. No real company evidence in public Git.

## Manual verification
Use the fictional JSON above; verify one medium-priority unreviewed finding, source and hash, replacement cancellation, changing priority and status, sorting, export and scope mismatch exclusion. Test SARIF with warning/error and verify unknown security priority. Test malformed files, oversized files, >100 results, UTF-8 errors, empty reports, cancellation, rotation and process death. Verify no network requests triggered by import.
