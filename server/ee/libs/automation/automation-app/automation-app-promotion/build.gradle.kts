dependencies {
    api(project(":server:ee:libs:automation:automation-promotion:automation-promotion-api"))

    implementation("org.jspecify:jspecify")
    implementation("org.springframework:spring-context")
    implementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:core:exception:exception-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    implementation(project(":server:libs:platform:platform-connection:platform-connection-api"))
    implementation(project(":server:ee:libs:automation:automation-api-platform:automation-api-platform-configuration:automation-api-platform-configuration-api"))
    implementation(project(":server:ee:libs:automation:automation-app:automation-app-api"))
    implementation(project(":server:ee:libs:automation:automation-configuration:automation-configuration-promotion"))

    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito:mockito-junit-jupiter")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testImplementation(project(":server:ee:libs:automation:automation-app:automation-app-service"))
}
