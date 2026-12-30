dependencies {
    api("org.springframework:spring-web")

    compileOnly("jakarta.servlet:jakarta.servlet-api")

    implementation("com.github.ben-manes.caffeine:caffeine")
    implementation("io.lettuce:lettuce-core")
    implementation("io.micrometer:micrometer-core")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-tx")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.data:spring-data-redis")
    implementation("org.springframework.security:spring-security-core")
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:message:message-broker:message-broker-redis-control"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:platform:platform-plan:platform-plan-api"))

    testImplementation("jakarta.servlet:jakarta.servlet-api")
    testImplementation("org.springframework.boot:spring-boot-data-redis")
    testImplementation("org.springframework.boot:spring-boot-security")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation(project(":server:libs:platform:platform-api"))
    testImplementation(project(":server:libs:platform:platform-plan:platform-plan-service"))
    testImplementation(project(":server:libs:platform:platform-security-web:platform-security-web-api"))
    testImplementation(project(":server:libs:test:test-support"))
}
