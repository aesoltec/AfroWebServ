package com.aesoltec.afrowebserv.data.security.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefensiveBatchSevenTest {

    @Test
    fun accessControlSast_detectsIdorMassAssignmentAndJwtBypass() {
        val code = """
            app.get('/users/:id', async (req, res) => {
                const order = await Order.findById(req.params.id);
                await User.create(req.body);
                const data = jwt.decode(token, verify=False);
                res.json(order);
            });
        """.trimIndent()

        val report = AccessControlSastAuditor.analyzeCode(code)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("SAST-IDOR-NO-OWNERSHIP"))
        assertTrue(ids.contains("SAST-MASS-ASSIGNMENT"))
        assertTrue(ids.contains("SAST-JWT-NO-VERIFY"))
        assertTrue(ids.contains("SAST-ROUTE-NO-AUTH-MW"))

        val guarded = """
            const user = await Order.findOne({ id: req.params.id, ownerId: req.user.id });
            if (!authorize(req.user, user)) return res.status(403);
        """.trimIndent()
        val guardedReport = AccessControlSastAuditor.analyzeCode(guarded)
        assertEquals(100, guardedReport.score)
        assertTrue(guardedReport.findings.isEmpty())
    }

    @Test
    fun xssSast_detectsDomSinksAndUnescapedTemplates() {
        val code = """
            el.innerHTML = userValue;
            <div dangerouslySetInnerHTML={{ __html: html }} />
            echo ${'$'}_GET['name'];
            return render_template_string(userTemplate)
            eval(rawScript);
        """.trimIndent()

        val report = XssAndTemplateSastAuditor.analyzeCode(code)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("SAST-DOM-INNERHTML"))
        assertTrue(ids.contains("SAST-FRAMEWORK-RAW-HTML"))
        assertTrue(ids.contains("SAST-PHP-UNESCAPED-ECHO"))
        assertTrue(ids.contains("SAST-SSTI-DYNAMIC-TEMPLATE"))
        assertTrue(ids.contains("SAST-JS-EVAL"))
        assertTrue(report.score < 20)

        val safe = """
            el.textContent = userValue;
            echo htmlspecialchars(${'$'}name, ENT_QUOTES, 'UTF-8');
        """.trimIndent()
        val safeReport = XssAndTemplateSastAuditor.analyzeCode(safe)
        assertEquals(100, safeReport.score)
    }

    @Test
    fun pathSsrfSast_detectsTraversalRedirectSsrfAndXxe() {
        val code = """
            fs.readFile(req.query.file, cb);
            res.redirect(req.query.next);
            const r = await fetch(req.body.webhookUrl);
            xmlParser.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
        """.trimIndent()

        val report = PathAndSsrfSastAuditor.analyzeCode(code)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("SAST-PATH-TRAVERSAL"))
        assertTrue(ids.contains("SAST-OPEN-REDIRECT"))
        assertTrue(ids.contains("SAST-SSRF-RAW-URL"))
        assertTrue(ids.contains("SAST-XXE-UNSAFE"))

        val safePath = """
            const resolved = path.normalize(req.query.file);
            if (!resolved.startsWith(BASE_DIR)) throw new Error("Denied");
            fs.readFile(resolved, cb);
        """.trimIndent()
        val safeReport = PathAndSsrfSastAuditor.analyzeCode(safePath)
        assertFalsePathTraversal(safeReport)
    }

    private fun assertFalsePathTraversal(report: PathSsrfSastReport) {
        assertTrue(report.findings.none { it.ruleId == "SAST-PATH-TRAVERSAL" })
    }

    @Test
    fun cmdDeserSast_detectsShellDeserAndWeakPrng() {
        val code = """
            subprocess.run(cmd, shell=True)
            val obj = unserialize(${'$'}payload);
            val data = yaml.load(raw);
            val token = Math.random().toString(36);
        """.trimIndent()

        val report = CommandAndDeserSastAuditor.analyzeCode(code)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("SAST-CMD-SHELL"))
        assertTrue(ids.contains("SAST-UNSAFE-DESER"))
        assertTrue(ids.contains("SAST-WEAK-PRNG"))
        assertTrue(report.score <= 35)

        val safe = """
            val data = yaml.load(raw, Loader=yaml.SafeLoader)
            val token = crypto.randomBytes(32).toString('hex')
        """.trimIndent()
        val safeReport = CommandAndDeserSastAuditor.analyzeCode(safe)
        assertEquals(100, safeReport.score)
    }
}
