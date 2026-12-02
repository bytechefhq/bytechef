val copyDocs = tasks.register<Copy>("copyDocs") {
    description = "Copies documentation files to resources"
    group = "build"

    from(rootProject.file("docs/content/docs")) {
        include("**/*.md", "**/*.mdx")
        exclude("reference/components/**", "reference/flow-controls/**")
    }
    into(layout.buildDirectory.dir("generated-resources/docs"))
}

val copyComponentDocs = tasks.register<Copy>("copyComponentDocs") {
    description = "Copies component README files to resources"
    group = "build"

    from(rootProject.file("server/libs/modules/components")) {
        include("*/src/main/resources/README.md", "*/src/main/resources/README.mdx")
        eachFile {
            val componentName = relativePath.segments[0]
            relativePath = RelativePath(true, "$componentName.mdx")
        }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("generated-resources/docs/reference/components"))
}

val copyEeComponentDocs = tasks.register<Copy>("copyEeComponentDocs") {
    description = "Copies EE component README files to resources"
    group = "build"

    from(rootProject.file("server/ee/libs/modules/components")) {
        include("*/src/main/resources/README.md", "*/src/main/resources/README.mdx")
        eachFile {
            val componentName = relativePath.segments[0]
            relativePath = RelativePath(true, "$componentName.mdx")
        }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("generated-resources/docs/reference/components"))
}

val copyTaskDispatcherDocs = tasks.register<Copy>("copyTaskDispatcherDocs") {
    description = "Copies task dispatcher README files to resources"
    group = "build"

    from(rootProject.file("server/libs/modules/task-dispatchers")) {
        include("*/src/main/resources/README.md", "*/src/main/resources/README.mdx")
        eachFile {
            val dispatcherName = relativePath.segments[0]
            relativePath = RelativePath(true, "$dispatcherName.mdx")
        }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("generated-resources/docs/reference/task-dispatchers"))
}

val copyEeTaskDispatcherDocs = tasks.register<Copy>("copyEeTaskDispatcherDocs") {
    description = "Copies EE task dispatcher README files to resources"
    group = "build"

    from(rootProject.file("server/ee/libs/modules/task-dispatchers")) {
        include("*/src/main/resources/README.md", "*/src/main/resources/README.mdx")
        eachFile {
            val dispatcherName = relativePath.segments[0]
            relativePath = RelativePath(true, "$dispatcherName.mdx")
        }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("generated-resources/docs/reference/task-dispatchers"))
}

val copyAllDocs = tasks.register("copyAllDocs") {
    description = "Copies all documentation files to resources"
    group = "build"

    dependsOn(copyDocs, copyComponentDocs, copyEeComponentDocs, copyTaskDispatcherDocs, copyEeTaskDispatcherDocs)
}

tasks.compileJava {
    finalizedBy(copyAllDocs)
}

tasks.processResources {
    dependsOn(copyAllDocs)
}

sourceSets {
    named("main") {
        resources {
            srcDir(layout.buildDirectory.dir("generated-resources"))
        }
    }
}

spotless {
    json {
        target("src/**/*.json")
        targetExclude("src/main/resources/docs/**")
    }
    yaml {
        target("src/**/*.yaml")
        targetExclude("src/main/resources/docs/**")
    }
}

dependencies {
    implementation(libs.com.github.mizosoft.methanol)
    implementation(libs.org.springaicommunity.spring.ai.agent.utils)
    implementation("com.openai:openai-java-client-okhttp")
    implementation("org.apache.commons:commons-lang3")
    implementation("org.springframework.ai:spring-ai-commons")
    implementation("org.springframework.ai:spring-ai-ollama")
    implementation("org.springframework.ai:spring-ai-openai")
    implementation("org.springframework.ai:spring-ai-pgvector-store")
    implementation("org.springframework.ai:spring-ai-autoconfigure-vector-store-pgvector")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.boot:spring-boot-jackson")
    implementation("org.springframework.ai:spring-ai-vector-store-advisor")
    implementation("org.springframework.data:spring-data-jdbc")
    implementation("org.springframework.security:spring-security-core")
    implementation("tools.jackson.core:jackson-databind")
    implementation(project(":server:libs:ai:ai-copilot:ai-copilot-agent-api"))
    implementation(project(":server:libs:automation:automation-ai:automation-ai-agent:automation-ai-agent-tool"))
    implementation(project(":spring-ai:spring-ag-ui:packages:core"))
    implementation(project(":spring-ai:spring-ag-ui:utils:json"))
    implementation(project(":spring-ai:spring-ag-ui:packages:server"))
    implementation(project(":spring-ai:spring-ag-ui:integrations:spring-ai"))
    implementation(project(":server:libs:ai:ai-mcp:ai-mcp-server-api"))
    implementation(project(":server:libs:atlas:atlas-configuration:atlas-configuration-api"))
    implementation(project(":server:libs:automation:automation-ai:automation-ai-agent:automation-ai-agent-api"))
    implementation(project(":server:libs:automation:automation-ai:automation-ai-mcp:automation-ai-mcp-api"))
    implementation(project(":server:libs:automation:automation-ai:automation-ai-tool"))
    implementation(project(":server:libs:automation:automation-asset-file:automation-asset-file-api"))
    implementation(project(":server:libs:automation:automation-configuration:automation-configuration-api"))
    implementation(project(":server:libs:automation:automation-data-table:automation-data-table-api"))
    implementation(project(":server:libs:automation:automation-knowledge-base:automation-knowledge-base-api"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-skill:platform-ai-skill-api"))
    implementation(project(":server:libs:config:app-config"))
    implementation(project(":server:libs:config:pgvector-config"))
    implementation(project(":server:libs:core:commons:commons-util"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-api"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-provider:platform-ai-provider-api"))
    implementation(project(":server:libs:platform:platform-ai:platform-ai-tool"))
    implementation(project(":server:libs:platform:platform-component:platform-component-api"))
    implementation(project(":server:libs:platform:platform-configuration:platform-configuration-api"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-task-dispatcher:platform-workflow-task-dispatcher-api"))
    implementation(project(":server:libs:platform:platform-workflow:platform-workflow-validator:platform-workflow-validator-api"))

    implementation(project(":server:libs:ai:ai-copilot:ai-copilot-api"))
    implementation(project(":server:libs:ai:ai-copilot:ai-copilot-tool-api"))

    implementation(project(":server:libs:core:tenant:tenant-api"))

    implementation(project(":server:libs:ai:ai-api"))
    implementation("org.springframework:spring-webmvc")
    implementation(project(":spring-ai:spring-ag-ui:servers:spring"))
    implementation(project(":server:libs:atlas:atlas-coordinator:atlas-coordinator-api"))
    implementation(project(":server:libs:platform:platform-api"))
    implementation(project(":server:libs:platform:platform-user:platform-user-api"))
    implementation("io.micrometer:micrometer-core")
    implementation("org.springframework.ai:spring-ai-client-chat")
    implementation(project(":server:libs:core:evaluator:evaluator-api"))
    implementation(project(":server:libs:platform:platform-security-web:platform-security-web-api"))

    testImplementation("org.springframework.ai:spring-ai-model")
    testImplementation(project(":server:libs:automation:automation-ai:automation-ai-mcp:automation-ai-mcp-tool"))
    testImplementation(project(":server:libs:automation:automation-configuration:automation-configuration-service"))
    testImplementation(project(":server:libs:automation:automation-configuration:automation-configuration-tool"))
    testImplementation(project(":server:libs:automation:automation-connection:automation-connection-tool"))
    testImplementation(project(":server:libs:automation:automation-data-table:automation-data-table-tool"))
    testImplementation(project(":server:libs:automation:automation-workflow:automation-workflow-execution:automation-workflow-execution-tool"))
    testImplementation(project(":server:libs:platform:platform-ai:platform-ai-skill:platform-ai-skill-tool"))
    testImplementation(project(":server:libs:platform:platform-component:platform-component-tool"))
    testImplementation(project(":server:libs:platform:platform-mcp:platform-mcp-api"))
    testImplementation(project(":server:libs:platform:platform-workflow:platform-workflow-tool"))
    testImplementation(project(":server:libs:test:test-support"))
    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito:mockito-junit-jupiter")
}
