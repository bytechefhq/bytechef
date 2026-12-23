dependencies {
    api(project(":server:libs:platform:platform-credential-store:platform-credential-store-api"))

    implementation("org.apache.commons:commons-lang3")
    implementation("org.springframework:spring-context")
    implementation(project(":server:libs:platform:platform-api"))

    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation(project(":server:libs:test:test-support"))
}
