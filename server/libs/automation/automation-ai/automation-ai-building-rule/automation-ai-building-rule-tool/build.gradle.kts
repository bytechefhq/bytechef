dependencies {
    implementation("org.apache.commons:commons-lang3")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework.ai:spring-ai-model")
    implementation(project(":server:libs:ai:ai-mcp:ai-mcp-server-api"))
    implementation(project(":server:libs:ai:ai-tool-api"))
    implementation(project(":server:libs:automation:automation-ai:automation-ai-building-rule:automation-ai-building-rule-api"))
    implementation(project(":server:libs:automation:automation-ai:automation-ai-tool-api"))
    implementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-tool-api"))
    implementation(project(":server:libs:platform:platform-user:platform-user-api"))

    testImplementation(project(":server:libs:test:test-support"))
}
