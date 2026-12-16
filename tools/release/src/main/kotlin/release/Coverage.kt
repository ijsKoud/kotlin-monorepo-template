package release

import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Covered and missed items (lines or branches) of one JaCoCo counter. */
data class Counter(val missed: Int, val covered: Int) {
    val percent get() = if (missed + covered == 0) 100.0 else 100.0 * covered / (missed + covered)
    override fun toString() = "%.1f%% (%d/%d)".format(Locale.ROOT, percent, covered, missed + covered)
}

/**
 * What the pull request knows about one project's coverage.
 * [line] is null when the project was built but wrote no report (it has no tests).
 * [branch] is null when the code has no branches.
 */
data class ProjectCoverage(val project: String, val ran: Boolean, val line: Counter?, val branch: Counter?)

/** The percentages a project must reach; 0 means "only report". */
data class Minimums(val line: Int, val branch: Int) {
    val any get() = line > 0 || branch > 0
}

/** Where the `jacocoTestReport` Gradle task writes a project's XML report, relative to the repository root. */
fun reportFile(project: Project) = File("${project.dir}/build/reports/jacoco/test/jacocoTestReport.xml")

/** Reads the totals JaCoCo writes as `<counter>` elements directly under `<report>`. */
fun parseReport(xml: String): Pair<Counter?, Counter?> {
    val factory = DocumentBuilderFactory.newInstance()
    // The report names a DTD that is not shipped with it; do not try to download it.
    factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
    val root = factory.newDocumentBuilder().parse(xml.byteInputStream()).documentElement
    val totals = (0 until root.childNodes.length).map { root.childNodes.item(it) }
        .filterIsInstance<Element>().filter { it.tagName == "counter" }
        .associate { it.getAttribute("type") to Counter(it.getAttribute("missed").toInt(), it.getAttribute("covered").toInt()) }
    return totals["LINE"] to totals["BRANCH"]
}

fun readCoverage(project: Project, ran: Boolean): ProjectCoverage {
    val report = reportFile(project)
    if (!ran || !report.exists()) return ProjectCoverage(project.path, ran, null, null)
    val (line, branch) = parseReport(report.readText())
    return ProjectCoverage(project.path, ran, line, branch)
}

/** Whether [coverage] reaches [minimums]. Projects that were not built are not judged; no report counts as 0%. */
fun meetsMinimums(coverage: ProjectCoverage, minimums: Minimums): Boolean {
    if (!coverage.ran) return true
    val lineOk = (coverage.line?.percent ?: 0.0) >= minimums.line
    val branchOk = coverage.branch == null || coverage.branch.percent >= minimums.branch
    return lineOk && branchOk
}

fun coverageMarkdown(rows: List<ProjectCoverage>, minimums: Minimums, testsPassed: Boolean): String {
    fun cell(c: ProjectCoverage, counter: Counter?) = when {
        !c.ran -> "not run"
        c.line == null -> "no tests"
        else -> counter?.toString() ?: "–"
    }

    val header = if (minimums.any) "| Project | Lines | Branches | Minimum |\n|---|---|---|---|" else "| Project | Lines | Branches |\n|---|---|---|"
    val table = rows.sortedBy { it.project }.joinToString("\n") { c ->
        val minimumCell = if (!minimums.any || !c.ran) "" else if (meetsMinimums(c, minimums)) " ✅ |" else " ❌ |"
        "| `${c.project}` | ${cell(c, c.line)} | ${cell(c, c.branch)} |$minimumCell"
    }
    val notes = listOfNotNull(
        if (testsPassed) null else "⚠️ Some tests failed, so this coverage is incomplete.",
        if (minimums.any) "Minimum per project: ${minimums.line}% of lines, ${minimums.branch}% of branches (`.github/pr-checks.yaml`)." else null,
    )
    return (listOf("### Coverage", "$header\n$table") + notes).joinToString("\n\n")
}
