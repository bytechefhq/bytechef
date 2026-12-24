dependencies {
    implementation("org.springframework:spring-context")
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-open-question:platform-open-question-api"))

    implementation(project(":server:ee:libs:core:remote:remote-client"))
}
