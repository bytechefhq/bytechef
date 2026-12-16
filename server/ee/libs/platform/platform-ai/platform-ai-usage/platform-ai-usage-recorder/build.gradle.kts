dependencies {
    implementation("io.micrometer:micrometer-core")
    implementation("org.springframework:spring-context")
    implementation(project(":server:ee:libs:platform:platform-ai:platform-ai-usage:platform-ai-usage-api"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:platform:platform-api"))

    testImplementation("org.awaitility:awaitility")
}
