dependencies {
    api(project(":server:ee:libs:platform:platform-ai:platform-ai-usage:platform-ai-usage-api"))
    api(project(":server:ee:libs:platform:platform-ai:platform-ai-usage:platform-ai-usage-remote-grpc-proto"))

    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework:spring-context")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:ee:libs:core:remote:remote-grpc"))
}
