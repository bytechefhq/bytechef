version="1.0"

dependencies {
    implementation("org.springframework:spring-context")
    implementation("org.apache.commons:commons-lang3")
    implementation(project(":sdks:backend:java:component-api"))
    implementation(project(":server:libs:platform:platform-data-table:platform-data-table-api"))
    implementation(project(":server:libs:core:commons:commons-util"))

    testImplementation(project(":server:libs:atlas:atlas-execution:atlas-execution-api"))
    testImplementation(project(":server:libs:atlas:atlas-worker:atlas-worker-api"))
    testImplementation(project(":server:libs:platform:platform-component:platform-component-context:platform-component-context-api"))
    testImplementation(project(":server:libs:platform:platform-component:platform-component-test-int-support"))
}
