package com.aesoltec.afrowebserv.data.security.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefensiveBatchFourTest {

    @Test
    fun containerAuditor_detectsDockerfileAndK8sRisks() {
        val k8s = """
            apiVersion: v1
            kind: Pod
            spec:
              hostNetwork: true
              containers:
                - name: app
                  image: myapp:latest
                  securityContext:
                    privileged: true
                    runAsUser: 0
                    allowPrivilegeEscalation: true
                  volumeMounts:
                    - mountPath: /var/run/docker.sock
        """.trimIndent()

        val report = ContainerAndK8sPolicyAuditor.analyzeManifest(k8s)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertEquals("Kubernetes YAML", report.formatDetected)
        assertTrue("CTR-PRIVILEGED" in ids)
        assertTrue("CTR-DOCKER-SOCK" in ids)
        assertTrue("CTR-HOST-NS" in ids)
        assertTrue("CTR-RUN-AS-ROOT" in ids)
        assertTrue("CTR-PRIV-ESC" in ids)
        assertTrue("CTR-LATEST-TAG" in ids)
        assertEquals(0, report.score)
    }

    @Test
    fun containerAuditor_passesHardenedDockerfile() {
        val dockerfile = """
            FROM eclipse-temurin:21-jre-alpine
            RUN addgroup -S app && adduser -S app -G app
            COPY app.jar /app/app.jar
            USER app
        """.trimIndent()
        val report = ContainerAndK8sPolicyAuditor.analyzeManifest(dockerfile)
        assertEquals("Dockerfile", report.formatDetected)
        assertTrue(report.findings.isEmpty())
        assertEquals(100, report.score)
    }

    @Test
    fun cloudIamAuditor_flagsWildcardAdminPublicPrincipalAndEscalation() {
        val policy = """
            {
              "Version": "2012-10-17",
              "Statement": [
                {
                  "Sid": "FullAdmin",
                  "Effect": "Allow",
                  "Principal": "*",
                  "Action": ["*", "iam:PassRole"],
                  "Resource": "*"
                }
              ]
            }
        """.trimIndent()

        val report = CloudIamPolicyAuditor.analyzePolicyJson(policy)
        assertNull(report.error)
        assertEquals(1, report.statementsCount)
        val ids = report.findings.map { it.ruleId }
        assertTrue(ids.any { it.startsWith("IAM-FULL-ADMIN") })
        assertTrue(ids.any { it.startsWith("IAM-PUBLIC-PRINCIPAL") })
        assertTrue(ids.any { it.startsWith("IAM-ESC-ACTIONS") })
        assertTrue(ids.any { it.startsWith("IAM-NO-MFA-COND") })
        assertEquals(18, report.score)
    }

    @Test
    fun cloudIamAuditor_passesLeastPrivilegeScopedPolicy() {
        val policy = """
            {
              "Version": "2012-10-17",
              "Statement": [
                {
                  "Sid": "ReadBucket",
                  "Effect": "Allow",
                  "Action": ["s3:GetObject"],
                  "Resource": ["arn:aws:s3:::prod-reports/*"],
                  "Condition": { "Bool": { "aws:MultiFactorAuthPresent": "true" } }
                }
              ]
            }
        """.trimIndent()

        val report = CloudIamPolicyAuditor.analyzePolicyJson(policy)
        assertNull(report.error)
        assertTrue(report.findings.isEmpty())
        assertEquals(100, report.score)
    }

    @Test
    fun sbomAuditor_flagsFloatingVersionsEolAndInsecureHttp() {
        val reqs = """
            # dependencies
            log4j-core==2.14.0
            requests>=2.28.0
            "jquery": "^1.12.4"
            --index-url http://insecure-repo.example.org/simple
        """.trimIndent()

        val report = SbomAndDependencyRiskAuditor.analyzeDependencies(reqs)
        assertTrue(report.dependenciesCount >= 3)
        assertTrue(report.findings.any { it.packageName.contains("log4j") && it.severity == FindingSeverity.CRITICAL })
        assertTrue(report.findings.any { it.packageName.contains("requests") && it.issue.contains("flottante") })
        assertTrue(report.findings.any { it.packageName.contains("jquery") })
        assertTrue(report.findings.any { it.issue.contains("HTTP") })
    }

    @Test
    fun syslogAuditor_aggregatesAuthFailsRootLoginsWebProbesAndTopIps() {
        val logs = """
            Dec 31 10:00:01 srv sshd[10]: Failed password for invalid user admin from 203.0.113.10 port 51234 ssh2
            Dec 31 10:00:02 srv sshd[11]: Failed password for invalid user test from 203.0.113.10 port 51235 ssh2
            Dec 31 10:01:00 srv sshd[12]: Accepted password for root from 198.51.100.5 port 44123 ssh2
            Dec 31 10:02:00 srv nginx: 203.0.113.10 - - "GET /.env HTTP/1.1" 404 153
            Dec 31 10:03:00 srv sudo: bob : 1 incorrect password attempt
        """.trimIndent()

        val report = SyslogAndAuthLogAnomalyAuditor.analyzeLogs(logs)
        val ids = report.findings.map { it.ruleId }.toSet()

        assertEquals(5, report.linesScanned)
        assertTrue("LOG-AUTH-FAILS" in ids)
        assertTrue("LOG-ROOT-LOGIN" in ids)
        assertTrue("LOG-SUDO-FAIL" in ids)
        assertTrue("LOG-WEB-PROBES" in ids)
        assertEquals("203.0.113.10", report.topSourceIps.first().first)
        assertEquals(3, report.topSourceIps.first().second)
    }
}
