dependencies {
    implementation("io.micrometer:micrometer-observation")
    implementation("io.projectreactor:reactor-core")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework.ai:spring-ai-client-chat")
    implementation("org.springframework.ai:spring-ai-model")
    implementation("org.springframework.security:spring-security-core")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:libs:ai:ai-agent-api"))
    implementation(project(":server:libs:ai:ai-api"))
    implementation(project(":server:libs:core:commons:commons-util"))

    testImplementation("io.projectreactor:reactor-test")
    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito:mockito-junit-jupiter")
    testImplementation(project(":server:libs:test:test-support"))
}
