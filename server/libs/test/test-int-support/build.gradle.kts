dependencies {
    api(project(":server:libs:config:jackson-config"))

    implementation("com.graphql-java:graphql-java")
    implementation("org.awaitility:awaitility")
    implementation("org.springframework:spring-test")
    implementation("org.springframework.boot:spring-boot-test")
    implementation("org.springframework.data:spring-data-commons")
    implementation("org.springframework.data:spring-data-jdbc")
    implementation("org.testcontainers:testcontainers")
    implementation("org.testcontainers:postgresql")
    implementation("org.springframework.boot:spring-boot-testcontainers")

    runtimeOnly("com.h2database:h2")
    runtimeOnly("com.zaxxer:HikariCP")
    runtimeOnly("org.postgresql:postgresql")
}
