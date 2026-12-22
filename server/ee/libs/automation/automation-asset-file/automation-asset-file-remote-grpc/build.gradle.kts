dependencies {
    api(project(":server:libs:automation:automation-asset-file:automation-asset-file-api"))

    api(project(":server:ee:libs:automation:automation-asset-file:automation-asset-file-remote-grpc-proto"))

    implementation("org.apache.commons:commons-lang3")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework:spring-context")
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:platform:platform-api"))
}
