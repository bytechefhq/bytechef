dependencies {
    implementation("org.springframework.graphql:spring-graphql")
    implementation(project(":server:libs:automation:automation-data-sync:automation-data-sync-api"))

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-graphql-test")
    testImplementation(project(":server:libs:test:test-int-support"))
}
