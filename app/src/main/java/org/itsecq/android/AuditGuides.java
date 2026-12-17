// SPDX-License-Identifier: Apache-2.0
package org.itsecq.android;

/** Fixed public references. No worksheet data is used to construct links. */
final class AuditGuides {
    private AuditGuides(){}
    static final String[] LABELS={
        "OWASP · User Privacy Protection",
        "OWASP · Multifactor Authentication",
        "OWASP · Cryptographic Storage",
        "OWASP · Secrets Management",
        "OWASP · Database Security",
        "OWASP · Multi Tenant Security",
        "OWASP · Logging",
        "OWASP · Vulnerable Dependency Management",
        "OWASP · Secure Cloud Architecture",
        "OWASP · Dependency Graph SBOM",
        "OWASP · Network Segmentation",
        "OWASP · Kubernetes Security",
        "OWASP · REST Security",
        "OWASP · Software Supply Chain Security",
        "OWASP · Threat Modeling",
        "OWASP · Access Control",
        "OWASP · Infrastructure as Code Security",
        "OWASP · Transport Layer Security",
        "Docker · OWASP",
        "CI/CD · OWASP",
        "Kubernetes · NetworkPolicy",
        "OPNsense · Firewall",
        "Ubuntu · UFW",
        "Kubernetes · Pod Security",
        "GitHub Actions",
        "Apache Airflow · Secrets",
        "OPNsense · VLAN",
        "restic · Repository",
        "restic · Restore",
        "OPNsense · WireGuard",
        "OPNsense · Guest Wi-Fi",
        "OPNsense · Interfaces",
        "Ubuntu Server",
        "Wikipedia · DMARC",
        "Wikipedia · Physical security",
        "Wikipedia · Incident management",
        "Wikipedia · Data lineage",
        "Wikipedia · Security awareness",
        "Wikipedia · Business continuity"
    };
    static final String[] URLS={
        "https://cheatsheetseries.owasp.org/cheatsheets/User_Privacy_Protection_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Multifactor_Authentication_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Cryptographic_Storage_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Secrets_Management_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Database_Security_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Multi_Tenant_Security_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Vulnerable_Dependency_Management_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Secure_Cloud_Architecture_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Dependency_Graph_SBOM_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Network_Segmentation_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Kubernetes_Security_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/REST_Security_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Software_Supply_Chain_Security_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Threat_Modeling_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Access_Control_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Infrastructure_as_Code_Security_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Transport_Layer_Security_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/Docker_Security_Cheat_Sheet.html",
        "https://cheatsheetseries.owasp.org/cheatsheets/CI_CD_Security_Cheat_Sheet.html",
        "https://kubernetes.io/docs/concepts/services-networking/network-policies/",
        "https://docs.opnsense.org/manual/firewall.html",
        "https://ubuntu.com/server/docs/how-to/security/firewalls/",
        "https://kubernetes.io/docs/concepts/security/pod-security-standards/",
        "https://docs.github.com/en/actions/reference/security/secure-use",
        "https://airflow.apache.org/docs/apache-airflow/stable/security/secrets/secrets-backend/index.html",
        "https://docs.opnsense.org/manual/how-tos/vlan_and_lagg.html",
        "https://restic.readthedocs.io/en/stable/045_working_with_repos.html",
        "https://restic.readthedocs.io/en/stable/050_restore.html",
        "https://docs.opnsense.org/manual/how-tos/wireguard-client.html",
        "https://docs.opnsense.org/manual/how-tos/guestnet.html",
        "https://docs.opnsense.org/manual/other-interfaces.html",
        "https://documentation.ubuntu.com/server/explanation/security/security_suggestions/",
        "https://en.wikipedia.org/wiki/DMARC",
        "https://en.wikipedia.org/wiki/Physical_security",
        "https://en.wikipedia.org/wiki/Computer_security_incident_management",
        "https://en.wikipedia.org/wiki/Data_lineage",
        "https://en.wikipedia.org/wiki/Information_security_awareness",
        "https://en.wikipedia.org/wiki/Business_continuity_planning"
    };
    // Module followed by source indices. Order follows asset_categories and controls.
    static final int[][] ASSETS={
        {0,10,26,21,22,30},{1,32,22},{2,32,1},{3,8,16},{4,4,2,5},{5,25,3,36},
        {6,1,15},{7,33,1},{8,12,19,24},{9,18,11,23,20},{10,28,27,38},{11,6,34,35}
    };
    static final int[][] CONTROLS={
        {14,0,36},{6,1,15},{4,2,3},{5,25,3,19},{4,4,15},{4,5,15},
        {10,28,27},{11,6},{1,7,9},{12,35,38},{14,0,4},{3,8,13},
        {1,9,7},{0,10,26,21,22,20},{0,29,21,1},{0,30,26,21},{1,32,22},
        {2,32,1},{6,15,1},{7,33,37},{3,8,16},{9,18,23,20,11},
        {8,12,17,15},{13,19,24,13,3},{1,7,9},{11,6,35},{12,34,38},
        {12,37,35},{14,36,14},{10,38,28}
    };
}
