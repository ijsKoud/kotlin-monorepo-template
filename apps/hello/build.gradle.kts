plugins { id("buildlogic.spring-service") }

dependencies {
    implementation(project(":packages:common"))
    implementation(project(":packages:spring"))
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}
