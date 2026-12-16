tasks.named<Test>("test") {
    inputs.file(rootProject.file("settings.gradle.kts"))
        .withPropertyName("settingsFile")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(rootProject.subprojects.map { it.buildFile })
        .withPropertyName("buildFiles")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
