val clientDirectory = rootProject.layout.projectDirectory.dir("client")

val buildMcpApps = providers.gradleProperty("buildMcpApps")
    .map { it.isEmpty() || it.toBoolean() }
    .getOrElse(false)

val buildAppViewer = tasks.register<Exec>("buildAppViewer") {
    description = "Builds the MCP App app-viewer widget from the client (npm run build:mcp-app-viewer; requires Node.js)."
    group = "build"

    dependsOn(":server:libs:platform:platform-mcp:platform-mcp-server-support:npmCiClient")

    workingDir = clientDirectory.asFile

    commandLine("npm", "run", "build:mcp-app-viewer")
}

tasks.processResources {
    if (buildMcpApps) {
        dependsOn(buildAppViewer)
    }

    from(clientDirectory.file("dist-mcp-apps/app-viewer/mcp-app-viewer.html")) {
        into("mcp-apps")
        rename { "app-viewer.html" }
    }
}

dependencies {
    compileOnly("jakarta.servlet:jakarta.servlet-api")

    implementation("io.modelcontextprotocol.sdk:mcp:${libs.versions.io.modelcontextprotocol.sdk.get()}")
    implementation("org.apache.commons:commons-lang3")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-webmvc")
    implementation("org.springframework.ai:mcp-spring-webmvc")
    implementation("org.springframework.ai:spring-ai-mcp")
    implementation("org.springframework.ai:spring-ai-model")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.security:spring-security-config")
    implementation("org.springframework.security:spring-security-core")
    implementation("org.springframework.security:spring-security-web")
    implementation(project(":server:ee:libs:automation:automation-app:automation-app-api"))
    implementation(project(":server:libs:ai:ai-api"))
    implementation(project(":server:libs:ai:ai-mcp:ai-mcp-server"))
    implementation(project(":server:libs:ai:ai-mcp:ai-mcp-server-api"))
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:config:jackson-config"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:exception:exception-api"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    implementation(project(":server:libs:platform:platform-data-table:platform-data-table-api"))
    implementation(project(":server:libs:platform:platform-mcp:platform-mcp-server-support"))
    implementation(project(":server:libs:platform:platform-security:platform-security-api"))
    implementation(project(":server:libs:platform:platform-security-web:platform-security-web-api"))
    implementation(project(":server:libs:platform:platform-user:platform-user-api"))

    testImplementation("jakarta.servlet:jakarta.servlet-api")
    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.springframework:spring-test")
    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation(project(":server:libs:test:test-support"))
}
