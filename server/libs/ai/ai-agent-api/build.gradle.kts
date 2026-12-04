dependencies {
    api(project(":server:libs:core:exception:exception-api"))

    implementation("org.springframework.ai:spring-ai-client-chat")
    implementation("org.springframework.ai:spring-ai-model")
    implementation("org.springframework.security:spring-security-core")
    implementation(project(":server:libs:platform:platform-ai:platform-ai-api"))
    implementation(project(":spring-ai:spring-ag-ui:packages:core"))
}
