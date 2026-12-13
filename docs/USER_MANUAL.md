# ITSECQ user manual

## Authorization and scope
Obtain written permission before checking any infrastructure. Record sites, systems, networks, exclusions, authorized testing times and contacts in Scope. Only check the explicitly authorized hostname. An unknown asset is not absent.

## Inventory and controls
Record asset types and counts and individual asset identifiers, categories, versions and roles. Enter dated, sanitized evidence or notes. Do not enter passwords, private keys, tokens, real customer records or confidential material unnecessary for the audit. Do not mark untested controls as passed. The HTTPS check is limited; no automatic internal scanning or version validation is implemented.

## Findings and remediation
Import authorized sanitized JSON/SARIF, review source severity, assign priority, link assets and record remediation and retest evidence. Imported findings and reviewer states are not independent validation. Export before replacing or clearing a batch; unsaved worksheet changes are held in memory. Share only with authorized recipients.

## Language and AI
Choose the language in Settings. The in-app manual is available in ten languages. Videos are not bundled. ChatGPT is optional and requires explicit account authorization. Optional self-hosted Ollama is now experimental. See LOCAL_AI.md for setup and model verification. No hosted AI provider is required.

## Encrypted save
Save audit lets you save a new encrypted copy or replace a selected same-scope snapshot. New audit clears the worksheet after confirmation. Load replaces the current worksheet and requires fresh authorization. Delete saved audit removes only the selected local encrypted copy, not exported reports or the current worksheet. Unsaved changes remain volatile. See AUDIT_VAULT.md.

## Optional ChatGPT connection (v0.1.10)
The former restriction on proprietary hosted AI has an explicit optional exception for ChatGPT. Open Settings > ChatGPT settings > Continue with ChatGPT and consent in the official browser. Refresh models or select Automatic. ChatGPT uses your plan/credits and is not open source. No separate API key, no audit data upload, no automatic fallback. Sign out from the same screen. The integration requires real-device testing. Ollama remains independent. The main action groups use three columns, reducing columns at large font sizes.

## Known vulnerabilities
Use OSV vulnerabilities after inventorying an authorized asset. Confirm the exact public package coordinates before each lookup. Results are advisory candidates, not verified findings; do not submit private package names. Export before closing to retain lookup results. See OSV_LOOKUP.md.

## NVD vulnerabilities
Select an authorized asset and verify its CPE 2.3 against the official dictionary. Confirm sending the CPE to NVD. Review CVE candidates and source scores; no match is not proof of security. Export to preserve results. See NVD_LOOKUP.md.

## Passive network inventory
Use Network inventory only on an authorized Wi-Fi/Ethernet network. Review local addresses, configured gateways and DNS; select candidates to import. IP addresses are observations, not proof of device identity or reachability. See NETWORK_INVENTORY.md.

## Announced services
On Android 13 or later use Announced services on an authorized network. Choose one service type, confirm and select candidates after the short local browse. An announcement is not a verified device, software version or vulnerability. See SERVICE_DISCOVERY.md.

## Identity review and risk dashboard
Attest a manually inventoried asset with evidence, then link network observations to it only after independent verification. The risk dashboard distinguishes candidate advisories and confirmed findings; do not treat counts as a risk score. See RISK_DASHBOARD.md.

## PDF report
Confirm scope and use Export PDF. Review the report and choose an authorized destination. PDF files are not encrypted and the selected storage provider may sync them. A failed write can leave a partial file. See PDF_REPORT.md.

## Multiple audits
Use New audit for a different company or scope. Save as new keeps other audits; Load and Delete require selection and confirmation. Up to 20 local snapshots. See AUDIT_VAULT.md.

## Guided audit
Open Results and reports > Guided audit. Select manual or automatic generic guidance and an authorized AI provider. Review every suggestion independently; no control is automatically verified. Pause/stop controls prevent new requests; an in-flight request may finish. See GUIDED_AUDIT.md.

## Saving AI guidance
Save the audit explicitly to preserve completed guidance. After loading, authorize the scope and open Guided audit to review saved responses. Restored guidance is read-only and sends no requests. To generate a fresh run, select New guidance run and confirm replacement of the current in-memory guidance. Matching authorized guidance is included separately in text and PDF reports as unverified recommendations.

## Evidence correlation
Open Results and reports > Evidence correlation in an authorized, consistent scope. Select a control to review related categories, assets and available advisory/finding counts. These are review-context links, not automatic compliance assessments. The report includes the summary. See EVIDENCE_CORRELATION.md.

## Objective technical checks
Confirm the enterprise scope and domain authorization before Check HTTPS and headers. Open Technical checks under Results and reports. The three limited criteria describe one response only and are not control compliance. See TECHNICAL_CHECKS.md.

## Remediation priority
Open Results and reports > Remediation priority to review confirmed open findings in a transparent local queue. Unknown classifications require review; the queue is not an absolute risk score. Select Review to edit an existing finding. See REMEDIATION_PRIORITY.md.

## Contextual help
Tap the ? beside a field to see an explanation and a fictional example. Replace the example with real, authorized non-secret evidence; help never fills the field or changes its status.

Long-press any explanation or example to select and copy text. Copy example copies only the fictional sample. Close help and paste in an editable field, then adapt it to actual verified information.

Tap ▾ beside an editable field to choose a suggested value or example template. Confirm before replacing the current text, then adapt it to actual authorized information. Existing selectors and ? help are unchanged.

Each editable field now offers nine suggested values or templates: the three original choices plus six new ones. Confirm and adapt to the actual audit.

## Automatic security analysis
Register exact installed versions and public OSV/NVD coordinates, authorize scope, select assets and confirm disclosure. Review current candidate advisories, fixed-version hints and PyPI published version. Stop when necessary. Consult vendor updates for unsupported products. See AUTOMATIC_AUDIT.md.

## Exploited vulnerability review
Automatic analysis now checks CISA KEV matches locally. Review matched candidates urgently, verify asset applicability, and consult the listed vendor advisory references before changes. See KEV_REVIEW.md.

## Working offline

When Android cannot verify an internet connection, ITSECQ pauses public updates. You can continue with local worksheets, the encrypted vault and local files. Previously retrieved information may be stale. After reconnecting, check the last refresh attempt and each source status. Use the refresh button if needed. A remote document provider may require a connection even when local storage is available.

## Backup verification

Keep the original until the new backup has been read back successfully. Incomplete writes, provider permission changes or verification errors can leave a partial encrypted file. Retry with a new destination. A portable backup and its password are required to transfer protected records across installations.
