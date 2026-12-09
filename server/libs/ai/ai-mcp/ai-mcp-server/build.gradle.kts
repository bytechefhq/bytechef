dependencies {
    implementation("org.springframework.ai:spring-ai-model")
    compileOnly("jakarta.servlet:jakarta.servlet-api")

    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework.ai:mcp-spring-webmvc")
    implementation("org.springframework.ai:spring-ai-mcp")
    implementation("org.springframework:spring-web")
    implementation("org.springframework.security:spring-security-web")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation(project(":server:libs:ai:ai-mcp:ai-mcp-server-api"))
    implementation(project(":server:libs:ai:ai-tool-api"))
    implementation(project(":server:libs:automation:automation-getting-started:automation-getting-started-api"))
    testImplementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-tool"))
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:config:jackson-config"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:core:tenant:tenant-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-component:platform-component-tool"))
    implementation(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    implementation(project(":server:libs:platform:platform-mcp:platform-mcp-server-support"))
    implementation(project(":server:libs:platform:platform-security:platform-security-api"))
    implementation(project(":server:libs:platform:platform-security-web:platform-security-web-api"))
    implementation(project(":server:libs:platform:platform-user:platform-user-api"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-tool"))

    testImplementation("jakarta.servlet:jakarta.servlet-api")
    testImplementation("io.modelcontextprotocol.sdk:mcp:${libs.versions.io.modelcontextprotocol.sdk.get()}")
    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.springframework:spring-test")
    testImplementation("org.springframework:spring-webmvc")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc")
    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.data:spring-data-jdbc")
    testImplementation("org.springframework.security:spring-security-config")
    testImplementation("org.springframework.security:spring-security-oauth2-jose")
    testImplementation("org.springframework.security:spring-security-oauth2-resource-server")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:postgresql")
    testImplementation(project(":server:libs:automation:automation-ai:automation-ai-a2a:automation-ai-a2a-api")) {
        isTransitive = false
    }
    testImplementation(project(":server:libs:automation:automation-ai:automation-ai-a2a-server")) {
        isTransitive = false
    }
    testImplementation(project(":server:libs:automation:automation-ai:automation-ai-mcp-server")) {
        isTransitive = false
    }
    testImplementation(project(":server:libs:automation:automation-ai:automation-ai-mcp:automation-ai-mcp-api")) {
        isTransitive = false
    }
    testImplementation(project(":server:libs:automation:automation-asset-file:automation-asset-file-api")) {
        isTransitive = false
    }
    testImplementation(project(":server:libs:automation:automation-ai:automation-ai-tool"))
    testImplementation(project(":server:libs:automation:automation-asset-file:automation-asset-file-tool"))
    testImplementation(project(":server:libs:automation:automation-data-table:automation-data-table-api")) {
        isTransitive = false
    }
    testImplementation(project(":server:libs:automation:automation-configuration:automation-configuration-tool"))
    testImplementation(project(":server:libs:automation:automation-data-table:automation-data-table-tool"))
    testImplementation(project(":server:libs:config:liquibase-config"))
    testImplementation(project(":server:libs:platform:platform-data-table:platform-data-table-api")) {
        isTransitive = false
    }
    testImplementation(project(":server:libs:platform:platform-mcp:platform-mcp-api")) {
        isTransitive = false
    }
    testImplementation(project(":server:libs:platform:platform-security:platform-security-service"))
    testImplementation(project(":server:libs:platform:platform-security-web:platform-security-web-impl"))
    testImplementation(project(":server:libs:test:test-int-support"))
    testImplementation(project(":server:libs:test:test-support"))
    testImplementation(testFixtures(project(":server:libs:platform:platform-security-web:platform-security-web-api")))

    testRuntimeOnly("org.postgresql:postgresql")
}
