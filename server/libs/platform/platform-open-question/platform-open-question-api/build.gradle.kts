dependencies {
    implementation("org.springframework.data:spring-data-commons")
    implementation("org.springframework.data:spring-data-relational")

    testImplementation(project(":server:libs:core:commons:commons-util"))
    testImplementation(project(":server:libs:test:test-support"))
}
