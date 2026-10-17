dependencies {
    api(project(":server:libs:ai:ai-copilot:ai-copilot-api"))
    api(project(":server:libs:core:exception:exception-api"))
    api(project(":server:libs:platform:platform-configuration:platform-configuration-api"))

    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.ai:spring-ai-commons")
    implementation("org.springframework.data:spring-data-jdbc")
    implementation("org.springframework:spring-webmvc")
    implementation(project(":server:libs:ai:ai-tool-api"))
    implementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:ee:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":spring-ai:spring-ag-ui:servers:spring"))

    testImplementation(project(":server:libs:test:test-support"))
    testImplementation("org.testcontainers:postgresql")
}
