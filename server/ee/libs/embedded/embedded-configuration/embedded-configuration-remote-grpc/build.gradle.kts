dependencies {
    api(project(":server:ee:libs:embedded:embedded-configuration:embedded-configuration-api"))
    api(project(":server:ee:libs:embedded:embedded-configuration:embedded-configuration-remote-grpc-proto"))
    api(project(":server:libs:automation:automation-configuration:automation-configuration-api"))

    implementation("org.springframework:spring-context")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:libs:atlas:atlas-execution:atlas-execution-api"))
    implementation(project(":server:libs:atlas:atlas-worker:atlas-worker-api"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:exception:exception-api"))
    implementation(project(":server:libs:platform:platform-connection:platform-connection-api"))

    implementation(project(":server:ee:libs:core:remote:remote-grpc"))
    implementation(project(":server:ee:libs:platform:platform-configuration:platform-configuration-remote-grpc"))

    testImplementation(project(":server:libs:test:test-support"))
}
