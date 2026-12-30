val archUnitProjects = rootProject.subprojects
    .filter { it.path.startsWith(":server:libs:") || it.path.startsWith(":server:ee:libs:") }
    .filter { !it.path.contains(":modules:components:") }
    .filter { !it.name.endsWith("test-support") && !it.name.endsWith("test-int-support") }
    .filter { it.path != project.path && it.buildFile.exists() }

dependencies {
    testImplementation(libs.com.tngtech.archunit)

    archUnitProjects.forEach { testImplementation(project(it.path)) }
}

tasks.named<Test>("test") {
    maxHeapSize = "3g"

    inputs.file(rootProject.file("settings.gradle.kts"))
        .withPropertyName("settingsFile")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(rootProject.subprojects.map { it.buildFile })
        .withPropertyName("buildFiles")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(
        listOf("server/libs/modules/components", "server/ee/libs/modules/components").map { componentsDir ->
            rootProject.fileTree(componentsDir) {
                include("**/src/main/java/**/*.java", "**/src/test/resources/definition/*.json")
                exclude("**/build/**")
            }
        })
        .withPropertyName("componentSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)

    if (providers.gradleProperty("freezeArchitectureViolations").isPresent) {
        systemProperty("archunit.freeze.refreeze", "true")
        systemProperty("archunit.freeze.store.default.allowStoreCreation", "true")
    }
}
