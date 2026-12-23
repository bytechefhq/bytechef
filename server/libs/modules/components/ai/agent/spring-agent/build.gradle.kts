dependencies {
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation(libs.org.springframework.experimental.ai.spring.ai.agent)
    implementation(project(":server:libs:atlas:atlas-configuration:atlas-configuration-api"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:evaluator:evaluator-api"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:modules:components:ai:agent"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-api"))

    testImplementation("org.awaitility:awaitility")
    testImplementation(project(":server:libs:core:evaluator:evaluator-impl"))
    testImplementation(project(":server:libs:modules:components:ai:agent:guardrails"))
    testImplementation(project(":server:libs:modules:components:ai:agent:utils"))
    testImplementation(project(":server:libs:modules:components:ai:llm"))
    testImplementation(project(":server:libs:platform:platform-component:platform-component-test-int-support"))
}
