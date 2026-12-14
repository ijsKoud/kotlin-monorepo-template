import org.jetbrains.kotlin.gradle.plugin.getKotlinPluginVersion
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("buildlogic.kotlin-library")
    `java-library`
    kotlin("plugin.spring")
    id("io.spring.dependency-management")
}

// Without this the BOM downgrades Kotlin, the compiler included. Services get it from the Boot plugin.
extra["kotlin.version"] = getKotlinPluginVersion()

// Versions of Spring artifacts come from the Boot BOM, the same ones the services get.
dependencyManagement { imports { mavenBom(SpringBootPlugin.BOM_COORDINATES) } }

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
