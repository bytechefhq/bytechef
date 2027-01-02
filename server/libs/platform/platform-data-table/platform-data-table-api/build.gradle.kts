dependencies {
    api("org.springframework:spring-web")
    api("org.springframework.data:spring-data-commons")
    api(project(":server:libs:core:exception:exception-api"))
    api(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    api(project(":server:libs:platform:platform-tag:platform-tag-api"))

    compileOnly("jakarta.servlet:jakarta.servlet-api")

    implementation("org.springframework.data:spring-data-jdbc")
    implementation(project(":server:libs:core:commons:commons-util"))

    testImplementation("jakarta.servlet:jakarta.servlet-api")
    testImplementation("org.springframework:spring-test")
}
