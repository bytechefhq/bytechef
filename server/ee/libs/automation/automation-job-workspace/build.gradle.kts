dependencies {
    implementation("org.springframework:spring-context")
    implementation(project(":server:ee:libs:platform:platform-job-workspace"))
    implementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:platform:platform-api"))

    testImplementation("org.assertj:assertj-core")
    testImplementation("org.mockito:mockito-core")
}
