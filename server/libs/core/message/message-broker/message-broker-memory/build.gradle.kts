dependencies {
    api(project(":server:libs:core:message:message-broker:message-broker-api"))

    implementation("io.micrometer:context-propagation")
    implementation("org.apache.commons:commons-lang3")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation(project(":server:libs:core:class-loader:class-loader-api"))
    implementation(project(":server:libs:core:commons:commons-util"))
}
