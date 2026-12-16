dependencies {
    api(project(":server:libs:core:exception:exception-api"))
    api(project(":server:libs:platform:platform-component:platform-component-api"))
    api(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    api(project(":server:libs:platform:platform-mcp:platform-mcp-api"))

    api("org.springframework:spring-expression")
    api("org.springframework.ai:spring-ai-client-chat")

    implementation("com.github.ben-manes.caffeine:caffeine")
    implementation("io.micrometer:context-propagation")
    implementation("org.apache.commons:commons-lang3")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework.ai:spring-ai-model")
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:evaluator:evaluator-api"))
    implementation(project(":server:libs:core:tenant:tenant-api"))

    testImplementation("org.awaitility:awaitility")
    testImplementation(project(":server:libs:core:evaluator:evaluator-impl"))
    testImplementation(project(":server:libs:test:test-support"))
}
