# Dependency triage — 2026-12-10

Baseline: v0.1.54-alpha, commit 0dcd85d08c15ce69c2dbf223f378f5e76624d39a. Workflow 48509288954 succeeded; security report 16383714530 recorded 128 unique Maven name/version pairs checked and 15 matching components. No matches in inventoried debug/release runtime scopes. All matches below require review; none are claimed fixed until the new report is available.

| Resolved component(s) | Version | Scope |
|---|---|---|
| com.google.guava:guava | 32.0.1-jre | build-root |
| com.google.protobuf:protobuf-java | 3.22.3 | build-root |
| commons-io:commons-io | 2.13.0 | build-root |
| io.netty:netty-codec, netty-codec-http, netty-codec-http2, netty-common, netty-handler, netty-handler-proxy | 4.1.93.Final | build-root |
| org.apache.commons:commons-compress | 1.21 | build-root |
| org.bitbucket.b_c:jose4j | 0.9.5 | build-root |
| org.bouncycastle:bcpkix-jdk18on, bcprov-jdk18on | 1.77 | build-root |
| org.jdom:jdom2 | 2.0.6 | build-root |
| org.json:json | 20250517 | test |

v0.1.55-alpha: update Android Gradle Plugin from 8.7.3 to 8.13.2 and Gradle from 8.9 to 8.13, retaining Java 17 and compile/target SDK 35. This is a conservative upgrade within AGP 8.x, not a claim that every transitive advisory is fixed. Update JSON-java test-only dependency to 20260719, the upstream patched version for GHSA-ghc9-756g-vrcv (CVE-2026-59171). Add a 1000-character bound on numeric-like runs outside quoted strings in shared SourcePayload precheck. No changes to Android platform org.json dependency. Re-run all tests, compare new resolved inventory and OSV report; review remaining build/test findings before beta. Do not blanket-force incompatible transitive versions or suppress advisories.

Sources: https://github.com/blas-llavero/itsecq/actions/runs/48509288954/artifacts/16383714530 ; https://developer.android.com/build/releases/agp-8-13-0-release-notes ; https://github.com/stleary/JSON-java/security/advisories/GHSA-ghc9-756g-vrcv ; https://central.sonatype.com/artifact/org.json/json/20260719 .

Additional static policy: selected Python AST checks for dynamic execution, unsafe deserialization calls, shell=True, verify=False and TLS bypass; selected Java checks for hostname-verifier changes, WebView scripting and Runtime.exec. Verify merged release manifest as well as source manifest. The rules are deliberately limited, no whole-program dataflow/SAST or exhaustive secret scanning claim. New fixture tests cover AST and merged-manifest behavior. CI validation pending.


## v0.1.55-alpha actual CI result
Workflow 48510294088 succeeded: static and merged-manifest gates passed, dependency check returned review-required (build/test matches). Security artifact 16386195559 contains exact resolved versions and advisory IDs. No runtime matches triggered the gate. Remaining build-tool advisories require review before beta.
