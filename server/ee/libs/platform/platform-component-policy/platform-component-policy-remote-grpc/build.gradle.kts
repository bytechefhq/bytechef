dependencies {
    api(project(":server:ee:libs:platform:platform-component-policy:platform-component-policy-api"))
    api(project(":server:ee:libs:platform:platform-component-policy:platform-component-policy-remote-grpc-proto"))

    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework:spring-context")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:libs:platform:platform-api"))

    implementation(project(":server:ee:libs:core:remote:remote-grpc"))
}
