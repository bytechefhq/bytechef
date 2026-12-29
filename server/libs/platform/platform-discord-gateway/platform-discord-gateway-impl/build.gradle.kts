dependencies {
    api(project(":server:libs:platform:platform-discord-gateway:platform-discord-gateway-api"))

    implementation("org.slf4j:slf4j-api")
    implementation("tools.jackson.core:jackson-databind")

    testImplementation("ch.qos.logback:logback-classic")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.awaitility:awaitility")
    testImplementation(project(":server:libs:test:test-support"))
}
