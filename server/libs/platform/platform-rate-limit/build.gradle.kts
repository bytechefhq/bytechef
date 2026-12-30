dependencies {
    implementation("com.github.ben-manes.caffeine:caffeine")
    implementation("io.lettuce:lettuce-core")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-tx")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.data:spring-data-redis")
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:core:message:message-broker:message-broker-redis-control"))

    testImplementation("org.springframework.boot:spring-boot-data-redis")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation(project(":server:libs:test:test-support"))
}
