plugins {
    kotlin("jvm")
    jacoco
}

repositories { mavenCentral() }

dependencies { testImplementation(kotlin("test")) }

kotlin { jvmToolchain(25) }

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport) // the pull request workflow reads this report
}

// The XML report lands in build/reports/jacoco/test/jacocoTestReport.xml.
tasks.jacocoTestReport { reports.xml.required = true }
