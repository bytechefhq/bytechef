dependencies {
    implementation("org.springframework:spring-context")
    implementation(project(":server:ee:libs:platform:platform-component-rule:platform-component-rule-api"))
    implementation(project(":server:libs:platform:platform-api"))

    implementation(project(":server:ee:libs:core:remote:remote-client"))
}
