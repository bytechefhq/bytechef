dependencies {
    api(project(":server:libs:platform:platform-open-question:platform-open-question-api"))
    api(project(":server:ee:libs:platform:platform-open-question:platform-open-question-remote-grpc-proto"))

    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework:spring-context")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:ee:libs:core:remote:remote-grpc"))
}
