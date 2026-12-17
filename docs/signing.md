# One ITSECQ package

The demo is inside org.itsecq.android. The separate preview is discontinued. No build automatically removes an installed package or migrates private data. Preserve existing installs until a portable backup has been tested. A device-bound backup may become unreadable after uninstalling.

## One-time owner setup

On a trusted computer with Python 3, JDK 17 and GitHub CLI authenticated as the repository owner, run `python tools/configure_signing.py` from the checkout. Only use this for a new signing identity. If you have an existing publisher key, use that identity instead. Keep the generated PKCS12 file offline with a separate backup of its password. Do not send either through chat. Only trusted administrators should be able to change workflows or main.

The helper pins the certificate digest as ITSECQ_CERT_SHA256 and provisions ITSECQ_STORE_PASSWORD and ITSECQ_STORE_B64 as Actions secrets. Run Android alpha build on main again. Verify the reported certificate digest matches your local copy before installation. The workflow refuses partial settings or an unexpected signer. Without any settings the test artifact uses a temporary key. Never distribute it as an upgrade. Increase versionCode for each update.

A new signing identity cannot update a package signed by a lost CI key. Once installed, owner-signed builds can update one another when the same key and application ID are retained.
