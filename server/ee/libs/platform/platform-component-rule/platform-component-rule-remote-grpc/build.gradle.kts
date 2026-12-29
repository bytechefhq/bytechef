dependencies {
    api(project(":server:ee:libs:platform:platform-component-rule:platform-component-rule-api"))
    api(project(":server:ee:libs:platform:platform-component-rule:platform-component-rule-remote-grpc-proto"))

    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework:spring-context")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:ee:libs:core:remote:remote-grpc"))
}
