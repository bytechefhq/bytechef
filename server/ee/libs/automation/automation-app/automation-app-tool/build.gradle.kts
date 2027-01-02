val appGuideFile = rootProject.layout.projectDirectory.file("client/src/app-runtime/GUIDE.md")

tasks.processResources {
    inputs.file(appGuideFile)
        .withPropertyName("appGuide")
        .withPathSensitivity(PathSensitivity.NONE)

    from(appGuideFile) {
        rename { "bytechef_app_guide.md" }
    }
}

val toolApprovalArgumentsFile = rootProject.layout.projectDirectory.file(
    "client/src/ee/pages/automation/ai-hub/messages/tests/toolApprovalArguments.json")

tasks.processTestResources {
    inputs.file(toolApprovalArgumentsFile)
        .withPropertyName("toolApprovalArguments")
        .withPathSensitivity(PathSensitivity.NONE)

    from(toolApprovalArgumentsFile)
}

dependencies {
    implementation("com.fasterxml.jackson.core:jackson-annotations")
    implementation("org.apache.commons:commons-lang3")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.ai:spring-ai-client-chat")
    implementation("org.springframework.ai:spring-ai-model")
    implementation("org.springframework.security:spring-security-core")
    implementation(project(":server:ee:libs:automation:automation-app:automation-app-api"))
    implementation(project(":server:libs:ai:ai-agent-api"))
    implementation(project(":server:libs:ai:ai-api"))
    implementation(project(":server:libs:ai:ai-copilot:ai-copilot-api"))
    implementation(project(":server:libs:ai:ai-mcp:ai-mcp-server-api"))
    implementation(project(":server:libs:ai:ai-tool-api"))
    implementation(project(":server:libs:automation:automation-ai:automation-ai-tool-api"))
    implementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:exception:exception-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    implementation(project(":server:libs:platform:platform-data-table:platform-data-table-api"))
    implementation(rootProject.libs.com.google.auto.service.auto.service.annotations)

    annotationProcessor(rootProject.libs.com.google.auto.service.auto.service)

    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core")
    testImplementation(project(":server:libs:test:test-support"))
}
