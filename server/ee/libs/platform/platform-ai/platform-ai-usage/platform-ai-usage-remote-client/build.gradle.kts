dependencies {
    implementation("org.springframework:spring-context")
    implementation(project(":server:ee:libs:core:remote:remote-client"))
    implementation(project(":server:ee:libs:platform:platform-ai:platform-ai-usage:platform-ai-usage-api"))
    implementation(project(":server:libs:platform:platform-api"))
}
