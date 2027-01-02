plugins {
    `java-test-fixtures`
}

configurations.testFixturesImplementation {
    extendsFrom(configurations.implementation.get())
}

tasks.withType<Test>().configureEach {
    systemProperty("liquibase.duplicateFileMode", "SILENT")
}

tasks.named<Test>("test") {
    inputs.files(
        rootProject.file("client/src/pages/automation/apps/utils/appLinkTexts.ts"),
        rootProject.file("client/src/pages/automation/apps/utils/appTableVisitorTexts.ts")
    ).withPathSensitivity(PathSensitivity.RELATIVE)
}

val tableCallCasesFile = rootProject.layout.projectDirectory.file(
    "client/src/app-runtime/sample/tests/tableCallCases.json")

tasks.processTestResources {
    inputs.file(tableCallCasesFile)
        .withPropertyName("tableCallCases")
        .withPathSensitivity(PathSensitivity.NONE)

    from(tableCallCasesFile)
}

dependencies {
    api(project(":server:ee:libs:automation:automation-app:automation-app-api"))

    implementation(libs.net.javacrumbs.shedlock.shedlock.spring)
    implementation("com.networknt:json-schema-validator")
    implementation("org.apache.commons:commons-lang3")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-tx")
    implementation("org.springframework.boot:spring-boot-actuator")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.data:spring-data-jdbc")
    implementation("org.springframework.security:spring-security-core")
    implementation("org.springframework.security:spring-security-oauth2-authorization-server")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":sdks:backend:java:component-api"))
    implementation(project(":server:libs:atlas:atlas-configuration:atlas-configuration-api"))
    implementation(project(":server:libs:atlas:atlas-coordinator:atlas-coordinator-api"))
    implementation(project(":server:libs:atlas:atlas-execution:atlas-execution-api"))
    implementation(project(":server:libs:atlas:atlas-file-storage:atlas-file-storage-api"))
    implementation(project(":server:libs:automation:automation-ai:automation-ai-agent:automation-ai-agent-api"))
    implementation(project(":server:libs:automation:automation-asset-file:automation-asset-file-api"))
    implementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:automation:automation-data-table:automation-data-table-api"))
    implementation(project(":server:libs:automation:automation-task:automation-task-api"))
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:config:async-config"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:exception:exception-api"))
    implementation(project(":server:libs:core:file-storage:file-storage-api"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-category:platform-category-api"))
    implementation(project(":server:libs:platform:platform-tag:platform-tag-api"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-api"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-skill:platform-ai-skill-api"))
    implementation(project(":server:libs:platform:platform-component:platform-component-api"))
    implementation(project(":server:libs:platform:platform-component:platform-component-context:platform-component-context-api"))
    implementation(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    implementation(project(":server:libs:platform:platform-connection:platform-connection-api"))
    implementation(project(":server:libs:platform:platform-data-table:platform-data-table-api"))
    implementation(project(":server:libs:platform:platform-file-storage:platform-file-storage-api"))
    implementation(project(":server:libs:platform:platform-knowledge-base:platform-knowledge-base-api"))
    implementation(project(":server:libs:platform:platform-oauth2-authorization-server"))
    implementation(project(":server:libs:platform:platform-security-web:platform-security-web-api"))
    implementation(project(":server:libs:platform:platform-external-invocation:platform-external-invocation-api"))
    implementation(project(":server:libs:platform:platform-user:platform-user-api"))
    implementation(project(":server:libs:platform:platform-webhook:platform-webhook-api"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-execution:platform-workflow-execution-api"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-task-dispatcher:platform-workflow-task-dispatcher-api"))
    implementation(project(":server:ee:libs:automation:automation-api-platform:automation-api-platform-configuration:automation-api-platform-configuration-api"))
    implementation(project(":server:ee:libs:automation:automation-app:automation-app-file-storage:automation-app-file-storage-api"))
    implementation(project(":server:ee:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:ee:libs:automation:automation-promotion:automation-promotion-api"))
    implementation(project(":server:ee:libs:platform:platform-component-rule:platform-component-rule-api"))
    implementation(project(":server:ee:libs:platform:platform-external-invocation-log:platform-external-invocation-log-api"))
    implementation(project(":server:ee:libs:platform:platform-resource-grant:platform-resource-grant-api"))

    testFixturesCompileOnly(rootProject.libs.com.github.spotbugs.spotbugs.annotations)

    testFixturesImplementation("org.springframework:spring-jdbc")

    testImplementation("com.zaxxer:HikariCP")
    testImplementation("io.micrometer:micrometer-core")
    testImplementation("org.apache.tika:tika-core:3.2.3")
    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito:mockito-junit-jupiter")
    testImplementation("org.postgresql:postgresql")
    testImplementation("jakarta.servlet:jakarta.servlet-api")
    testImplementation("org.springframework:spring-webmvc")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation(project(":server:ee:libs:automation:automation-app:automation-app-rest"))
    testImplementation(project(":server:libs:automation:automation-asset-file:automation-asset-file-file-storage:automation-asset-file-file-storage-api"))
    testImplementation(project(":server:libs:automation:automation-asset-file:automation-asset-file-file-storage:automation-asset-file-file-storage-impl"))
    testImplementation(project(":server:libs:automation:automation-asset-file:automation-asset-file-service"))
    testImplementation(project(":server:libs:config:jackson-config"))
    testImplementation(project(":server:libs:config:liquibase-config"))
    testImplementation(project(":server:libs:core:commons:commons-data"))
    testImplementation(project(":server:libs:core:encryption:encryption-impl"))
    testImplementation(project(":server:libs:core:file-storage:file-storage-base64-impl"))
    testImplementation(project(":server:libs:core:file-storage:file-storage-filesystem-impl"))
    testImplementation(project(":server:libs:platform:platform-category:platform-category-service"))
    testImplementation(project(":server:libs:platform:platform-connection:platform-connection-service"))
    testImplementation(project(":server:libs:platform:platform-data-table:platform-data-table-file-storage:platform-data-table-file-storage-api"))
    testImplementation(project(":server:libs:platform:platform-data-table:platform-data-table-file-storage:platform-data-table-file-storage-impl"))
    testImplementation(project(":server:libs:platform:platform-data-table:platform-data-table-service"))
    testImplementation(project(":server:libs:platform:platform-oauth2:platform-oauth2-api"))
    testImplementation(project(":server:libs:platform:platform-tag:platform-tag-service"))
    testImplementation(project(":server:libs:platform:platform-user:platform-user-service"))
    testImplementation(project(":server:libs:platform:platform-external-invocation:platform-external-invocation-service"))
    testImplementation(project(":server:libs:test:test-int-support"))
    testImplementation(project(":server:libs:test:test-support"))
    testImplementation(project(":server:ee:libs:automation:automation-app:automation-app-file-storage:automation-app-file-storage-impl"))
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
}
