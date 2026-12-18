subprojects {
    apply(plugin = "com.bytechef.java-library-conventions")
}

tasks.register("copyApiJars") {
    val componentApiJar = project(":sdks:backend:java:component-api").tasks.named<Jar>("jar")
    val definitionApiJar = project(":sdks:backend:java:definition-api").tasks.named<Jar>("jar")

    dependsOn(componentApiJar, definitionApiJar)

    inputs.files(componentApiJar, definitionApiJar)

    val cliLibsDir = rootProject.layout.projectDirectory.dir("cli/cli-app/libs")

    outputs.dir(cliLibsDir)

    doLast {
        project.copy {
            from(componentApiJar)
            from(definitionApiJar)
            into(cliLibsDir)
        }
    }
}
