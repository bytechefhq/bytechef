dependencies {
    compileOnly("org.liquibase:liquibase-core")

    implementation("org.apache.commons:commons-lang3")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-jdbc")
    implementation("org.springframework.ai:spring-ai-model")
    implementation("org.springframework.ai:spring-ai-model-chat-memory-repository-jdbc")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation(project(":server:libs:modules:components:ai:agent:chat-memory:chat-memory-jdbc"))
    implementation(project(":spring-ai:spring-ai-session-store"))

    testImplementation("com.h2database:h2")
    testImplementation("org.liquibase:liquibase-core")
    testImplementation("org.postgresql:postgresql")
    testImplementation("org.springframework.ai:spring-ai-session-jdbc")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:postgresql")
}
