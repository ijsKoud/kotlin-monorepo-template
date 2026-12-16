package release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoverageTest {
    private val report = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <!DOCTYPE report PUBLIC "-//JACOCO//DTD Report 1.1//EN" "report.dtd">
        <report name="x"><package name="p"><counter type="LINE" missed="9" covered="9"/></package>
        <counter type="LINE" missed="2" covered="6"/><counter type="BRANCH" missed="1" covered="1"/></report>"""

    @Test
    fun readsTheTotalsNotThePackages() {
        val (line, branch) = parseReport(report)
        assertEquals(Counter(2, 6), line)
        assertEquals(Counter(1, 1), branch)
    }

    @Test
    fun minimumsJudgeOnlyProjectsThatRan() {
        val minimums = Minimums(line = 80, branch = 0)
        assertTrue(meetsMinimums(ProjectCoverage(":a", true, Counter(2, 8), null), minimums))
        assertFalse(meetsMinimums(ProjectCoverage(":a", true, Counter(3, 7), null), minimums))
        assertFalse(meetsMinimums(ProjectCoverage(":a", true, null, null), minimums)) // no tests is 0%
        assertTrue(meetsMinimums(ProjectCoverage(":a", false, null, null), minimums))
    }

    @Test
    fun tableShowsStatesAndOnlyShowsMinimumsWhenSet() {
        val rows = listOf(
            ProjectCoverage(":b", false, null, null),
            ProjectCoverage(":a", true, Counter(2, 6), null),
            ProjectCoverage(":c", true, null, null),
        )
        val plain = coverageMarkdown(rows, Minimums(0, 0), testsPassed = true)
        assertTrue("| `:a` | 75.0% (6/8) | – |" in plain)
        assertTrue("| `:b` | not run | not run |" in plain)
        assertTrue("| `:c` | no tests | no tests |" in plain)
        assertFalse("Minimum" in plain)

        val strict = coverageMarkdown(rows, Minimums(80, 0), testsPassed = false)
        assertTrue("| `:a` | 75.0% (6/8) | – | ❌ |" in strict)
        assertTrue("Some tests failed" in strict)
    }
}
