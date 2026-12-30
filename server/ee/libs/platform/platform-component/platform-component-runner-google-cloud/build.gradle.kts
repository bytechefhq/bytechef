dependencies {
    implementation("com.google.api-client:google-api-client:2.8.1")
    implementation("com.google.apis:google-api-services-batch:v1-rev20251112-2.0.0")
    implementation("com.google.apis:google-api-services-compute:v1-rev20251110-2.0.0")
    implementation("com.google.apis:google-api-services-logging:v2-rev20251128-2.0.0")
    implementation("com.google.apis:google-api-services-run:v2-rev20251205-2.0.0")
    implementation("com.google.apis:google-api-services-storage:v1-rev20251118-2.0.0")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation(project(":server:ee:libs:platform:platform-component:platform-component-runner-virtual-machine"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-component:platform-component-runner:platform-component-runner-api"))

    testImplementation("org.testcontainers:testcontainers")
    testImplementation(project(":server:ee:libs:modules:components:google-cloud"))
    testImplementation(project(":server:libs:platform:platform-component:platform-component-api"))
    testImplementation(project(":server:libs:test:test-support"))
}
