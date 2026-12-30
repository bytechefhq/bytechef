dependencies {
    implementation("ch.qos.logback:logback-core")
    implementation("jakarta.servlet:jakarta.servlet-api")
    implementation("io.micrometer:micrometer-core")
    implementation("io.micrometer:micrometer-tracing")
    implementation("io.opentelemetry:opentelemetry-api")
    implementation("io.opentelemetry:opentelemetry-common")
    implementation("io.opentelemetry:opentelemetry-exporter-otlp")
    implementation("io.opentelemetry:opentelemetry-sdk-common")
    implementation("io.opentelemetry.instrumentation:opentelemetry-logback-appender-1.0:2.32.0-alpha")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-web")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.boot:spring-boot-opentelemetry")
    implementation("software.amazon.awssdk:auth")
    implementation(project(":server:libs:config:app-config"))

    // The logback appender brings this library in a version of its own. It must match the OpenTelemetry version that
    // Spring Boot manages, or the OpenTelemetry SDK fails to start.
    runtimeOnly("io.opentelemetry:opentelemetry-api-incubator:1.68.0-alpha")

    testImplementation("io.opentelemetry:opentelemetry-sdk-testing")
    testImplementation("software.amazon.awssdk:http-auth-aws")
}
