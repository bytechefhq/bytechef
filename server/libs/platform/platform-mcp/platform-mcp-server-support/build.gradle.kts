val mcpAppNames = listOf(
    "ai-agent-viewer", "api-collection-viewer", "code-workflow-viewer", "custom-component-viewer", "data-table-viewer",
    "file-viewer", "workflow-execution-viewer", "workflow-viewer")

val clientDirectory = rootProject.layout.projectDirectory.dir("client")

val buildMcpApps = providers.gradleProperty("buildMcpApps")
    .map { it.isEmpty() || it.toBoolean() }
    .getOrElse(false)

fun toTaskSuffix(name: String): String =
    name.split("-").joinToString("") { word -> word.replaceFirstChar { it.uppercase() } }

val npmCiClient = tasks.register<Exec>("npmCiClient") {
    description = "Installs the client npm dependencies the MCP App widgets build from (requires Node.js)."
    group = "build"

    workingDir = clientDirectory.asFile

    commandLine("npm", "ci")
}

mcpAppNames.forEach { name ->
    val buildTask = tasks.register<Exec>("build${toTaskSuffix(name)}") {
        description = "Builds the MCP App $name widget from the client (npm run build:mcp-$name; requires Node.js)."
        group = "build"

        dependsOn(npmCiClient)

        workingDir = clientDirectory.asFile

        commandLine("npm", "run", "build:mcp-$name")
    }

    tasks.processResources {
        if (buildMcpApps) {
            dependsOn(buildTask)
        }

        from(clientDirectory.file("dist-mcp-apps/$name/mcp-$name.html")) {
            into("mcp-apps")
            rename { "$name.html" }
        }
    }
}

tasks.register("buildMcpApps") {
    description = "Builds all MCP App widgets from the client (npm ci + npm run build:mcp-<name>; requires Node.js)."
    group = "build"

    dependsOn(mcpAppNames.map { "build${toTaskSuffix(it)}" })
}

dependencies {
    implementation("io.modelcontextprotocol.sdk:mcp:${libs.versions.io.modelcontextprotocol.sdk.get()}")
    implementation("org.apache.commons:commons-lang3")
    implementation("org.springframework.ai:mcp-spring-webmvc")
    implementation("org.slf4j:slf4j-api")
    implementation("io.projectreactor:reactor-core")

    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
}
