package com.aesoltec.afrowebserv.data.security.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefensiveBatchFiveTest {

    @Test
    fun reverseProxy_detectsNginxIssues() {
        val cfg = """
            server_tokens on;
            server_name example.com;
            ssl_protocols TLSv1 TLSv1.1 TLSv1.2;
            ssl_ciphers RC4-SHA:HIGH;
            autoindex on;
            proxy_ssl_verify off;
            add_header Access-Control-Allow-Origin *;
            location /stub_status {
                stub_status on;
            }
        """.trimIndent()

        val report = ReverseProxyConfigAuditor.analyzeConfig(cfg)
        assertEquals("NGINX", report.detectedServer)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("PROXY-VERSION-EXPOSED"))
        assertTrue(ids.contains("PROXY-AUTOINDEX"))
        assertTrue(ids.contains("PROXY-WEAK-TLS"))
        assertTrue(ids.contains("PROXY-WEAK-CIPHER"))
        assertTrue(ids.contains("PROXY-TLS-VERIFY-OFF"))
        assertTrue(ids.contains("PROXY-CORS-WILDCARD"))
        assertTrue(ids.contains("PROXY-STATUS-EXPOSED"))
        assertTrue(ids.contains("PROXY-DOTFILES"))
        assertTrue(ids.contains("PROXY-SEC-HEADERS"))
        assertTrue(report.score < 50)
    }

    @Test
    fun reverseProxy_hardenedNginxScoresHigh() {
        val cfg = """
            server_tokens off;
            server_name secure.example.com;
            ssl_protocols TLSv1.2 TLSv1.3;
            add_header Strict-Transport-Security "max-age=31536000";
            add_header X-Frame-Options "DENY";
            add_header X-Content-Type-Options "nosniff";
            location ~ /\.(?!well-known) { deny all; }
        """.trimIndent()

        val report = ReverseProxyConfigAuditor.analyzeConfig(cfg)
        assertEquals(100, report.score)
        assertTrue(report.findings.isEmpty())
    }

    @Test
    fun sshVpn_detectsWeakSshConfig() {
        val cfg = """
            Protocol 1
            PermitEmptyPasswords yes
            PermitRootLogin yes
            PasswordAuthentication yes
            X11Forwarding yes
            MaxAuthTries 10
            Ciphers 3des-cbc
        """.trimIndent()

        val report = SshAndVpnConfigAuditor.analyzeConfig(cfg)
        assertEquals("OpenSSH (sshd_config)", report.detectedFormat)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("SSH-EMPTY-PASSWORD"))
        assertTrue(ids.contains("SSH-PROTO-1"))
        assertTrue(ids.contains("SSH-ROOT-LOGIN"))
        assertTrue(ids.contains("SSH-PASSWORD-AUTH"))
        assertTrue(ids.contains("SSH-WEAK-ALGO"))
        assertTrue(ids.contains("SSH-X11"))
        assertTrue(ids.contains("SSH-MAX-AUTH-HIGH"))
        assertTrue(report.score < 30)
    }

    @Test
    fun sshVpn_detectsOpenVpnAndWireGuard() {
        val ovpn = """
            dev tun
            proto udp
            cipher BF-CBC
            auth MD5
            comp-lzo
        """.trimIndent()
        val ovpnReport = SshAndVpnConfigAuditor.analyzeConfig(ovpn)
        assertEquals("OpenVPN", ovpnReport.detectedFormat)
        val ovpnIds = ovpnReport.findings.map { it.ruleId }.toSet()
        assertTrue(ovpnIds.contains("OVPN-WEAK-CIPHER"))
        assertTrue(ovpnIds.contains("OVPN-WEAK-AUTH"))
        assertTrue(ovpnIds.contains("OVPN-COMP-LZO"))
        assertTrue(ovpnIds.contains("OVPN-NO-TLS-CRYPT"))

        val wg = """
            [Interface]
            PrivateKey = xxx
            [Peer]
            Endpoint = vpn.example.com:51820
            AllowedIPs = 0.0.0.0/0
        """.trimIndent()
        val wgReport = SshAndVpnConfigAuditor.analyzeConfig(wg)
        assertEquals("WireGuard", wgReport.detectedFormat)
        assertTrue(wgReport.findings.any { it.ruleId == "WG-NO-PSK" })
        assertTrue(wgReport.findings.any { it.ruleId == "WG-FULL-TUNNEL-WIDE" })
    }

    @Test
    fun dnsServer_detectsBindAndMikrotikRisks() {
        val bind = """
            options {
                allow-recursion { any; };
                allow-transfer { any; };
                dnssec-validation no;
                version "9.18.0";
                edns-udp-size 4096;
            };
        """.trimIndent()
        val bindReport = DnsServerPolicyAuditor.analyzeConfig(bind)
        assertEquals("BIND9", bindReport.detectedServer)
        val ids = bindReport.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("DNS-OPEN-RECURSION"))
        assertTrue(ids.contains("DNS-OPEN-AXFR"))
        assertTrue(ids.contains("DNS-DNSSEC-DISABLED"))
        assertTrue(ids.contains("DNS-VERSION-EXPOSED"))
        assertTrue(ids.contains("DNS-EDNS-AMPLIFICATION"))
        assertTrue(ids.contains("DNS-NO-RRL"))

        val ros = "/ip dns\nset allow-remote-requests=yes servers=1.1.1.1"
        val rosReport = DnsServerPolicyAuditor.analyzeConfig(ros)
        assertEquals("MikroTik RouterOS DNS", rosReport.detectedServer)
        assertTrue(rosReport.findings.any { it.ruleId == "DNS-MIKROTIK-REMOTE" })
    }

    @Test
    fun ciCd_detectsGitHubActionsRisksAndCleanWorkflow() {
        val badYaml = """
            on: pull_request_target
            permissions: write-all
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@main
                    with:
                      ref: ${'$'}{{ github.event.pull_request.head.sha }}
                  - run: echo "${'$'}{{ github.event.issue.title }}"
                  - run: curl -fsSL https://example.com/install.sh | bash
                  - run: echo ${'$'}{{ secrets.API_TOKEN }}
                  - run: ssh -o StrictHostKeyChecking=no user@host
        """.trimIndent()
        val report = CiCdPipelinePolicyAuditor.analyzePipeline(badYaml)
        assertEquals("GitHub Actions", report.detectedPlatform)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("CICD-WRITE-ALL"))
        assertTrue(ids.contains("CICD-PR-TARGET-CHECKOUT"))
        assertTrue(ids.contains("CICD-SCRIPT-INJECTION"))
        assertTrue(ids.contains("CICD-UNPINNED-ACTION"))
        assertTrue(ids.contains("CICD-CURL-PIPE-SH"))
        assertTrue(ids.contains("CICD-SECRET-ECHO"))
        assertTrue(ids.contains("CICD-SSH-STRICT-NO"))
        assertEquals(0, report.score)

        val goodYaml = """
            on: push
            permissions:
              contents: read
            jobs:
              test:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@11bd71901bbe5b1630ceea73d27597364c9af683
                  - run: ./gradlew test
        """.trimIndent()
        val goodReport = CiCdPipelinePolicyAuditor.analyzePipeline(goodYaml)
        assertEquals(100, goodReport.score)
        assertTrue(goodReport.findings.isEmpty())
    }
}
