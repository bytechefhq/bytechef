dependencies {
    api(project(":server:ee:libs:platform:platform-api-connector:platform-api-connector-configuration:platform-api-connector-configuration-api"))
    api(project(":server:ee:libs:platform:platform-api-connector:platform-api-connector-configuration:platform-api-connector-configuration-remote-grpc-proto"))

    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework:spring-context")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:core:file-storage:file-storage-api"))

    implementation(project(":server:ee:libs:core:remote:remote-grpc"))
}
