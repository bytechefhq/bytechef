dependencies {
    compileOnly("jakarta.servlet:jakarta.servlet-api")

    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-web")
    implementation("org.springframework.security:spring-security-core")
    implementation(project(":server:libs:atlas:atlas-coordinator:atlas-coordinator-api"))
    implementation(project(":server:libs:automation:automation-data-table:automation-data-table-api"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-data-table:platform-data-table-api"))

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-oauth2-core")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation(project(":server:libs:core:exception:exception-api"))
    testImplementation(project(":server:libs:core:rest:rest-impl"))
    testImplementation(project(":server:libs:platform:platform-data-table:platform-data-table-service"))
    testImplementation(project(":server:libs:test:test-int-support"))
}
