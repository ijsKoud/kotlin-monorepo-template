plugins { id("buildlogic.spring-library") }

dependencies {
    api("org.springframework.boot:spring-boot-starter-webmvc")
    // Declared here, not in the version catalog: this package syncs to derived repos and the catalog does not.
    api("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}
