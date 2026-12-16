package release

import kotlin.system.exitProcess

private const val USAGE = """usage:
  release check-title <title>
  release affected --graph FILE --base REF          Gradle task names to build/test, one per line
  release plan --graph FILE [--format json|markdown] [--pr-title T --pr-base REF]
  release coverage --graph FILE --base REF [--min-line N] [--min-branch N] [--tests-passed true|false]
                                                    Markdown coverage table for the PR comment; exits 2 when a minimum is missed"""

/** Exit code of `coverage` when a project is below a minimum, so callers can tell it from a crash (1). */
private const val EXIT_MINIMUM_MISSED = 2

fun main(args: Array<String>) {
    val opts = args.drop(1).chunked(2).filter { it.size == 2 }.associate { (k, v) -> k.removePrefix("--") to v }
    when (args.firstOrNull()) {
        "check-title" -> {
            val title = args.getOrNull(1) ?: fail(USAGE)
            if (!isConventional(title)) fail("PR title must follow Conventional Commits, e.g. 'feat(hello): add endpoint' or 'fix!: drop old field'. Got: $title")
        }
        "affected" -> {
            val graph = readGraph(opts["graph"] ?: fail(USAGE))
            graph.affected(changedFiles(opts["base"] ?: fail(USAGE)))
                .filter { graph.projects.getValue(it).dir.isNotEmpty() }
                .sorted().forEach { println("$it:build") }
        }
        "plan" -> {
            val graph = readGraph(opts["graph"] ?: fail(USAGE))
            val prTitle = opts["pr-title"]
            val prBase = opts["pr-base"]
            val pr = if (prTitle != null && prBase != null) Commit(prTitle, "", changedFiles(prBase)) else null
            val releases = plan(
                graph,
                previous = { lastVersion(it.dir.substringAfterLast('/'))?.second },
                commitsSince = { s ->
                    val tag = lastVersion(s.dir.substringAfterLast('/'))?.first
                    // In PR mode the real history ends at the base branch; the PR itself is appended as one squashed commit.
                    val head = prBase ?: "HEAD"
                    commitsIn(if (tag == null) head else "$tag..$head") + listOfNotNull(pr)
                },
            )
            println(if (opts["format"] == "markdown") markdown(releases, pr != null) else json(releases))
        }
        "coverage" -> {
            val graph = readGraph(opts["graph"] ?: fail(USAGE))
            val affected = graph.affected(changedFiles(opts["base"] ?: fail(USAGE)))
            val rows = graph.projects.values.filter { it.dir.isNotEmpty() }.map { readCoverage(it, ran = it.path in affected) }
            val minimums = Minimums(opts["min-line"]?.toInt() ?: 0, opts["min-branch"]?.toInt() ?: 0)
            println(coverageMarkdown(rows, minimums, testsPassed = opts["tests-passed"] != "false"))
            if (!rows.all { meetsMinimums(it, minimums) }) exitProcess(EXIT_MINIMUM_MISSED)
        }
        else -> fail(USAGE)
    }
}

private fun fail(msg: String): Nothing {
    System.err.println(msg)
    exitProcess(1)
}

private fun json(releases: List<Release>) = releases.joinToString(",", """{"releases":[""", "]}") {
    """{"service":"${it.service}","project":"${it.project}","previous":${it.previous?.let { v -> "\"$v\"" } ?: "null"},"version":"${it.version}","tag":"${it.tag}","bump":"${it.bump?.name?.lowercase()}"}"""
}

private fun markdown(releases: List<Release>, dryRun: Boolean): String {
    val head = if (dryRun) "### Release preview\nIf merged as titled, this PR would release:" else "### Release plan"
    if (releases.isEmpty()) return "$head\n\nNothing: no service is affected."
    return "$head\n\n| Service | Bump | Version |\n|---|---|---|\n" +
        releases.joinToString("\n") { "| `${it.service}` | ${it.bump?.name?.lowercase()} | ${it.previous ?: "new"} → **${it.version}** |" }
}
