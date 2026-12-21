dependencies {
    api(project(":sdks:backend:java:definition-api"))
    api(project(":server:libs:core:exception:exception-api"))

    api("com.github.spotbugs:spotbugs-annotations")
    api("tools.jackson.core:jackson-databind")

    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:platform:platform-api"))

    testImplementation(project(":server:libs:test:test-support"))
}
