dependencies {
    implementation(libs.io.swagger.core.v3.swagger.annotations)
    implementation("org.springframework:spring-web")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation(project(":server:ee:libs:platform:platform-ai:platform-ai-usage:platform-ai-usage-api"))
    implementation(project(":server:libs:platform:platform-api"))

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}
