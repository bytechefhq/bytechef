dependencies {
    implementation("org.springframework.ai:spring-ai-session")
    implementation("org.springframework.ai:spring-ai-session-advisor")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:libs:platform:platform-component:platform-component-api"))
    implementation(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
}
