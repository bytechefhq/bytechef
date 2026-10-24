dependencies {
    api("org.springframework.data:spring-data-commons")
    api(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    api(project(":server:libs:core:exception:exception-api"))
    api(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    implementation("org.springframework.data:spring-data-jdbc")
    implementation(project(":server:libs:core:commons:commons-data"))
    implementation(project(":server:libs:core:commons:commons-util"))
}
