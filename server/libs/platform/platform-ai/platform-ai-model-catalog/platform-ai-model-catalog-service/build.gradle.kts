import java.net.URI

dependencies {
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-web")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.slf4j:slf4j-api")
    implementation("tools.jackson.core:jackson-databind")

    api(project(":server:libs:platform:platform-ai:platform-ai-model-catalog:platform-ai-model-catalog-api"))

    implementation(project(":server:libs:config:app-config"))

    testImplementation("org.assertj:assertj-core")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito:mockito-junit-jupiter")
}

spotless {
    json {
        target("src/**/*.json")
    }
}

val modelsDevSnapshotDir = layout.buildDirectory.dir("generated/models-dev")

val downloadModelsDevSnapshot by tasks.registering {
    val target = modelsDevSnapshotDir.map { it.file("config/model-catalog/models-dev-api.json") }

    outputs.dir(modelsDevSnapshotDir)
    onlyIf { !target.get().asFile.exists() }
    notCompatibleWithConfigurationCache("Performs a network fetch")

    doLast {
        val file = target.get().asFile
        val partial = File(file.parentFile, "${file.name}.part")

        file.parentFile.mkdirs()

        try {
            URI("https://models.dev/api.json").toURL().openStream().use { input ->
                partial.outputStream().use { output -> input.copyTo(output) }
            }

            partial.renameTo(file)

            logger.lifecycle("Downloaded the models.dev snapshot to $file")
        } catch (exception: Exception) {
            partial.delete()

            logger.warn("Could not download the models.dev snapshot, building without it: ${exception.message}")
        }
    }
}

sourceSets {
    main {
        resources.srcDir(files(modelsDevSnapshotDir).builtBy(downloadModelsDevSnapshot))
    }
}
