val componentLibraries by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false

    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
    }
}

dependencies {
    componentLibraries(project(":sdks:backend:java:component-api"))
    componentLibraries(project(":sdks:backend:java:definition-api"))

    implementation("org.apache.commons:commons-lang3")
    implementation(libs.org.jsoup)
    implementation("org.springframework.ai:spring-ai-client-chat")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.yaml:snakeyaml")
    implementation("tools.jackson.core:jackson-databind")
    implementation(libs.io.swagger.parser.v3.swagger.parser)
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-tx")
    implementation("org.springframework.security:spring-security-core")
    implementation(project(":cli:commands:component:init:openapi"))
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:config:cache-config"))
    implementation(project(":sdks:backend:java:component-api"))
    implementation(project(":server:libs:ai:ai-copilot:ai-copilot-api"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-api"))
    implementation(project(":server:libs:platform:platform-api"))

    implementation(project(":server:ee:libs:platform:platform-api-connector:platform-api-connector-configuration:platform-api-connector-configuration-api"))
    implementation(project(":server:ee:libs:platform:platform-api-connector:platform-api-connector-file-storage:platform-api-connector-file-storage-api"))


    implementation("org.springframework.data:spring-data-jdbc")

    testImplementation("org.springframework.data:spring-data-jdbc")
    testImplementation("org.springframework.security:spring-security-config")
    testImplementation(project(":server:ee:libs:platform:platform-api-connector:platform-api-connector-file-storage:platform-api-connector-file-storage-impl"))
    testImplementation(project(":server:ee:libs:platform:platform-audit:platform-audit-api"))
    testImplementation(project(":server:ee:libs:platform:platform-audit:platform-audit-service"))
    testImplementation(project(":server:libs:core:commons:commons-data"))
    testImplementation(project(":server:libs:core:file-storage:file-storage-filesystem-impl"))
    testImplementation(project(":server:libs:config:liquibase-config"))
    testImplementation(project(":server:libs:test:test-int-support"))
    testImplementation(project(":server:libs:test:test-support"))
}

tasks.processResources {
    from(componentLibraries) {
        into("libs")
        rename { fileName -> fileName.replace(Regex("-[0-9.]+\\.jar$"), ".jar") }
    }
}
