version="1.0"

dependencies {
    implementation("org.springframework.ai:spring-ai-rag")
    implementation("org.springframework.ai:spring-ai-systemone")
    implementation(project(":server:libs:platform:platform-component:platform-component-api"))

    testImplementation("org.mockito:mockito-core")
}
