val appRuntimeDirectory = rootProject.layout.projectDirectory.dir("client/src/app-runtime")
val appGuideFile = appRuntimeDirectory.file("GUIDE.md")

tasks.processResources {
    inputs.file(appGuideFile)
        .withPropertyName("appGuide")
        .withPathSensitivity(PathSensitivity.NONE)

    from(appGuideFile) {
        rename { "bytechef_app_guide.md" }
    }
}

tasks.test {
    inputs.files(appRuntimeDirectory.file("worker/appModule.ts"), appRuntimeDirectory.file("worker/components.tsx"))
        .withPropertyName("appRuntimeExports")
        .withPathSensitivity(PathSensitivity.NONE)

    systemProperty("bytechef.appRuntimeDirectory", appRuntimeDirectory.asFile.path)
}

dependencies {
    implementation("org.apache.commons:commons-lang3")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework.ai:spring-ai-client-chat")
    implementation("org.springframework.ai:spring-ai-model")
    implementation("org.springframework.security:spring-security-core")
    implementation(project(":server:ee:libs:automation:automation-app:automation-app-api"))
    implementation(project(":server:libs:ai:ai-agent-api"))
    implementation(project(":server:libs:ai:ai-api"))
    implementation(project(":server:libs:ai:ai-copilot:ai-copilot-api"))
    implementation(project(":server:libs:ai:ai-tool-api"))
    implementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:exception:exception-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    implementation(rootProject.libs.com.google.auto.service.auto.service.annotations)

    annotationProcessor(rootProject.libs.com.google.auto.service.auto.service)

    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core")
    testImplementation(project(":server:libs:test:test-support"))
}
